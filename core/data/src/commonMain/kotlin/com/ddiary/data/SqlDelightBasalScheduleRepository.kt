package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.BasalScheduleRepository
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.insulin.InsulinUnits
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [BasalScheduleRepository]; the injected I/O dispatcher runs both writes
 * and observations (docs/specs/0003-core-data.md; ADR 0007). No rows means Off; `save` replaces
 * every row in one transaction, so a 2-dose schedule shrinks to 1 dose atomically.
 */
class SqlDelightBasalScheduleRepository(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) : BasalScheduleRepository {
    private val queries = database.basalScheduleQueries

    override fun observeSchedule(): Flow<BasalSchedule?> =
        queries.selectAll().asFlow().mapToList(ioDispatcher).map { rows ->
            rows.takeIf { it.isNotEmpty() }?.let { stored ->
                BasalSchedule(
                    insulinId = stored.first().insulin_id,
                    doses = stored.map { row ->
                        ScheduledBasalDose(
                            localMinuteOfDay = row.local_minute_of_day.toInt(),
                            standardDose = InsulinUnits(row.standard_dose_units),
                        )
                    },
                )
            }
        }

    override suspend fun save(schedule: BasalSchedule?): Unit = withContext(ioDispatcher) {
        database.transaction {
            queries.deleteAll()
            schedule?.doses?.forEachIndexed { index, dose ->
                queries.insertDose(
                    dose_index = index.toLong(),
                    local_minute_of_day = dose.localMinuteOfDay.toLong(),
                    standard_dose_units = dose.standardDose.units,
                    insulin_id = schedule.insulinId,
                )
            }
        }
    }
}
