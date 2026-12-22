package com.ddiary.dataf

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.ddiary.common.Clock
import com.ddiary.dataf.db.LevelFDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** SQLDelight adapter for [ModelProfileRepository] (docs/specs/0009-data-f.md item 3b). */
class SqlDelightModelProfileRepository(
    private val database: LevelFDatabase,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ModelProfileRepository {
    private val profileQueries = database.modelProfileQueries
    private val timingQueries = database.manualInsulinTimingQueries
    private val writeProfile: (update: (nowMs: Long) -> Unit) -> Unit = { update ->
        updateProfileRow(database, clock, update)
    }

    override fun observe(): Flow<ModelProfile> =
        profileQueries.select().asFlow().mapToOneOrNull(ioDispatcher)
            .map { row ->
                row?.let {
                    ModelProfile(
                        bodyWeightKg = it.body_weight_kg,
                        manualIsfMgDlPerU = it.manual_isf_mg_dl_per_u,
                        manualCarbFactorMgDlPerG = it.manual_carb_factor_mg_dl_per_g,
                        updatedAtMs = it.updated_at_ms,
                        manualPoolKcalPerHour = it.manual_pool_kcal_per_hour,
                        manualLiquidKcalPerHour = it.manual_liquid_kcal_per_hour,
                        manualSolidLagMinutes = it.manual_solid_lag_minutes,
                    )
                } ?: ModelProfile(null, null, null, null)
            }
            .wrapStorageFailures()

    override suspend fun setBodyWeight(kg: Double?) {
        require(kg == null || (kg.isFinite() && kg in MIN_WEIGHT_KG..MAX_WEIGHT_KG)) {
            "Body weight must be within $MIN_WEIGHT_KG..$MAX_WEIGHT_KG kg"
        }
        withContext(ioDispatcher) { writeProfile { now -> profileQueries.setBodyWeight(kg, now) } }
    }

    override suspend fun setManualIsf(mgDlPerU: Double?) {
        requirePositiveOrNull(mgDlPerU, "Manual ISF")
        withContext(ioDispatcher) { writeProfile { now -> profileQueries.setManualIsf(mgDlPerU, now) } }
    }

    override suspend fun setManualCarbFactor(mgDlPerG: Double?) {
        requirePositiveOrNull(mgDlPerG, "Manual carb factor")
        withContext(ioDispatcher) { writeProfile { now -> profileQueries.setManualCarbFactor(mgDlPerG, now) } }
    }

    override suspend fun setManualPoolKcalPerHour(kcalPerHour: Double?) {
        requirePositiveOrNull(kcalPerHour, "Manual R")
        withContext(ioDispatcher) {
            writeProfile { now -> profileQueries.setManualPoolKcalPerHour(kcalPerHour, now) }
        }
    }

    override suspend fun setManualLiquidKcalPerHour(kcalPerHour: Double?) {
        requirePositiveOrNull(kcalPerHour, "Manual R_L")
        withContext(ioDispatcher) {
            writeProfile { now -> profileQueries.setManualLiquidKcalPerHour(kcalPerHour, now) }
        }
    }

    override suspend fun setManualSolidLagMinutes(minutes: Double?) {
        require(minutes == null || (minutes.isFinite() && minutes >= 0.0)) {
            "Manual solid lag must be finite and not negative"
        }
        withContext(ioDispatcher) { writeProfile { now -> profileQueries.setManualSolidLagMinutes(minutes, now) } }
    }

    override fun observeManualTimings(): Flow<List<ManualInsulinTiming>> =
        timingQueries.selectAll().asFlow().mapToList(ioDispatcher)
            .map { rows ->
                rows.map {
                    ManualInsulinTiming(it.insulin_id, it.peak_minutes, it.duration_minutes, it.updated_at_ms)
                }
            }
            .wrapStorageFailures()

    override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) {
        require(insulinId.isNotBlank()) { "Insulin id must not be blank" }
        require(peakMinutes.isFinite() && durationMinutes.isFinite() && peakMinutes > 0 &&
            peakMinutes < durationMinutes / 2) {
            "Timing needs 0 < peak < duration / 2"
        }
        withContext(ioDispatcher) {
            storageCall {
                timingQueries.upsert(insulinId, peakMinutes, durationMinutes, clock.nowUtcEpochMs())
            }
        }
    }

    override suspend fun clearManualTiming(insulinId: String) {
        withContext(ioDispatcher) {
            storageCall { timingQueries.deleteById(insulinId) }
        }
    }

    private companion object {
        const val MIN_WEIGHT_KG = 20.0
        const val MAX_WEIGHT_KG = 300.0
    }
}

private fun requirePositiveOrNull(value: Double?, name: String) {
    require(value == null || (value.isFinite() && value > 0)) { "$name must be finite and positive" }
}

/** The single row is created on the first write; [update] then touches only its own column. */
private fun updateProfileRow(database: LevelFDatabase, clock: Clock, update: (nowMs: Long) -> Unit) {
    storageCall {
        val now = clock.nowUtcEpochMs()
        database.transaction {
            database.modelProfileQueries.ensureRow(now)
            update(now)
        }
    }
}
