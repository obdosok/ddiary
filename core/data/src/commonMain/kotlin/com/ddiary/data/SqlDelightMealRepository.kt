package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.meal.MealComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [MealRepository]; the injected I/O dispatcher runs both writes and reads,
 * so composition roots keep SQLite off the main thread (docs/specs/0003-core-data.md; ADR 0007).
 * Imported meals normally carry zero components; the range read hides soft-deleted rows and returns
 * meals ordered by event time then id with components in stored order.
 */
class SqlDelightMealRepository(
    database: LevelADatabase,
    ioDispatcher: CoroutineDispatcher,
) : SqlDelightRecordActions(
    database = database,
    ioDispatcher = ioDispatcher,
    softDeleteQuery = { id, deletedAtMs ->
        database.mealQueries.softDeleteActive(deleted_at_ms = deletedAtMs, id = id)
    },
    restoreQuery = { id -> database.mealQueries.restoreDeleted(id = id) },
),
    MealRepository {
    private val queries = database.mealQueries
    private val importWriter = MealImportWriter(queries)
    private val mapper = MealRowMapper(queries)

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult =
        withContext(ioDispatcher) {
            var written = 0
            var ignored = 0
            database.transaction {
                for (write in writes) {
                    if (importWriter.apply(write)) written++ else ignored++
                }
            }
            MealImportWriteResult(written = written, ignored = ignored)
        }

    override suspend fun insertManual(reading: MealReading): Unit = withContext(ioDispatcher) {
        database.transaction {
            val meal = reading.meal
            queries.insert(
                id = reading.id,
                timestamp_utc_ms = reading.eventTime.utcEpochMs,
                utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
                source = reading.source.value,
                external_id = reading.externalId,
                source_revision = reading.sourceRevision,
                updated_at_ms = reading.updatedAtMs,
                deleted_at_ms = null,
                deleted_by = null,
                text = meal.text,
                portion_factor = meal.portionFactor,
                duration_minutes = meal.duration?.minutes?.toLong(),
                photo_file_ref = null,
                reported_carbs_g = meal.reportedCarbsGrams,
                reported_protein_g = meal.reportedProteinGrams,
                reported_fat_g = meal.reportedFatGrams,
                carbs_source = meal.carbsSource?.code,
                analysis_text = meal.analysis,
                search_key = mealSearchKey(meal.text, meal.components.map { it.name }),
            )
            importWriter.insertComponents(reading.id, meal.components)
            queries.insertPhotos(reading)
        }
    }

    override suspend fun findActiveById(id: String): MealReading? = withContext(ioDispatcher) {
        queries.selectActiveById(id).executeAsOneOrNull()?.let { row ->
            mapper.toMealReading(row, mapper.componentsFor(row.id), mapper.photosFor(row.id))
        }
    }

    override suspend fun update(reading: MealReading): Boolean = withContext(ioDispatcher) {
        var changed = false
        database.transaction {
            val meal = reading.meal
            changed = queries.updateActive(
                id = reading.id,
                timestamp_utc_ms = reading.eventTime.utcEpochMs,
                utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
                text = meal.text,
                portion_factor = meal.portionFactor,
                duration_minutes = meal.duration?.minutes?.toLong(),
                updated_at_ms = reading.updatedAtMs,
                search_key = mealSearchKey(meal.text, meal.components.map { it.name }),
            ).value > 0L
            if (changed) {
                queries.deleteComponents(reading.id)
                importWriter.insertComponents(reading.id, meal.components)
                queries.deletePhotos(reading.id)
                queries.insertPhotos(reading)
            }
        }
        changed
    }


    override fun observeMealsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<MealReading>> =
        queries.selectMealsBetween(from_utc_ms = fromUtcEpochMs, to_utc_ms = toUtcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> withContext(ioDispatcher) { mapper.toMealReadings(rows) } }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> =
        queries.selectHasMealsBefore(utcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { counts -> counts.first() > 0L }

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> =
        queries.selectLatestMeals(limit)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> withContext(ioDispatcher) { mapper.toMealReadings(rows) } }

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> =
        withContext(ioDispatcher) {
            val rows = queries.searchMeals(query = query.lowercase(), limit = limit.toLong()).executeAsList()
            mapper.toMealReadings(rows)
        }

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> =
        withContext(ioDispatcher) {
            queries.searchComponents(query = query.lowercase(), limit = limit.toLong())
                .executeAsList()
                .map(mapper::toSearchedComponent)
        }

    override fun observeMealsMatching(query: String): Flow<List<MealReading>> =
        queries.observeMealsMatching(query = query.lowercase())
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> withContext(ioDispatcher) { mapper.toMealReadings(rows) } }
}
