package com.ddiary.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.ddiary.data.db.LevelADatabase
import com.ddiary.data.db.Meal
import com.ddiary.data.db.Meal_component
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * SQLDelight adapter for [MealRepository]; the injected I/O dispatcher runs both writes and reads,
 * so composition roots keep SQLite off the main thread (docs/specs/0003-core-data.md; ADR 0007).
 * Imported meals carry zero components; the range read hides soft-deleted rows and returns meals
 * ordered by event time then id with components in stored order.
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
                photo_file_ref = reading.photoFileRef,
                reported_carbs_g = meal.reportedCarbsGrams,
                reported_protein_g = meal.reportedProteinGrams,
                reported_fat_g = meal.reportedFatGrams,
                carbs_source = meal.carbsSource?.code,
                analysis_text = meal.analysis,
            )
            importWriter.insertComponents(reading.id, meal.components)
        }
    }

    override suspend fun findActiveById(id: String): MealReading? = withContext(ioDispatcher) {
        queries.selectActiveById(id).executeAsOneOrNull()?.let(::toMealReading)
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
            ).value > 0L
            if (changed) {
                queries.deleteComponents(reading.id)
                importWriter.insertComponents(reading.id, meal.components)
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
            .map { rows -> withContext(ioDispatcher) { rows.map(::toMealReading) } }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> =
        queries.selectHasMealsBefore(utcEpochMs)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { counts -> counts.first() > 0L }

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> =
        queries.selectLatestMeals(limit)
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> withContext(ioDispatcher) { rows.map(::toMealReading) } }

    private fun toMealReading(row: Meal): MealReading {
        val components = queries.selectComponentsByMealId(row.id).executeAsList().map(::toComponent)
        return MealReading(
            id = row.id,
            meal = MealRecord(
                text = row.text,
                components = components,
                reportedCarbsGrams = row.reported_carbs_g,
                reportedProteinGrams = row.reported_protein_g,
                reportedFatGrams = row.reported_fat_g,
                carbsSource = row.carbs_source?.let(CarbsSource::fromCode),
                analysis = row.analysis_text,
                source = SourceId(row.source),
                portionFactor = row.portion_factor,
                duration = row.duration_minutes?.let(::toDuration),
            ),
            eventTime = EventTime(
                utcEpochMs = row.timestamp_utc_ms,
                utcOffsetSeconds = row.utc_offset_sec.toInt(),
            ),
            externalId = row.external_id,
            updatedAtMs = row.updated_at_ms,
            sourceRevision = row.source_revision,
            photoFileRef = row.photo_file_ref,
        )
    }

    private fun toComponent(row: Meal_component): MealComponent = MealComponent(
        name = row.name,
        naturalUnit = NaturalUnit.fromCode(row.unit_code),
        unitCount = row.quantity,
        macrosPerUnit = Macronutrients(
            carbsGrams = row.carbs_g,
            proteinGrams = row.protein_g,
            fatGrams = row.fat_g,
        ),
        gramsPerUnit = row.grams_per_unit,
        texture = row.texture?.let(MealTexture::fromCode),
        isDish = row.is_dish != 0L,
        macroSource = row.macro_source?.let(MacroSource::fromCode),
    )

    private fun toDuration(minutes: Long): MealDuration? =
        if (minutes in 0L..Int.MAX_VALUE.toLong()) MealDuration.fromMinutes(minutes.toInt()) else null
}
