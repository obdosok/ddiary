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

    override fun observe(): Flow<ModelProfile> =
        profileQueries.select().asFlow().mapToOneOrNull(ioDispatcher)
            .map { row ->
                row?.let {
                    ModelProfile(
                        bodyWeightKg = it.body_weight_kg,
                        manualIsfMgDlPerU = it.manual_isf_mg_dl_per_u,
                        manualCarbFactorMgDlPerG = it.manual_carb_factor_mg_dl_per_g,
                        updatedAtMs = it.updated_at_ms,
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

    private fun writeProfile(update: (nowMs: Long) -> Unit) {
        storageCall {
            val now = clock.nowUtcEpochMs()
            database.transaction {
                profileQueries.ensureRow(now)
                update(now)
            }
        }
    }

    private fun requirePositiveOrNull(value: Double?, name: String) {
        require(value == null || (value.isFinite() && value > 0)) { "$name must be finite and positive" }
    }

    private companion object {
        const val MIN_WEIGHT_KG = 20.0
        const val MAX_WEIGHT_KG = 300.0
    }
}
