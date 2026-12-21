package com.ddiary.data

import com.ddiary.data.db.Meal
import com.ddiary.data.db.MealQueries
import com.ddiary.data.db.Meal_component
import com.ddiary.data.db.Meal_photo
import com.ddiary.data.db.SearchComponents
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord

/** Maps generated meal rows to domain/diary records, loading components in chunked `IN` queries. */
internal class MealRowMapper(private val queries: MealQueries) {
    fun toMealReadings(rows: List<Meal>): List<MealReading> {
        if (rows.isEmpty()) return emptyList()
        val mealIds = rows.map { it.id }
        val componentsByMealId = queries.selectComponentsByMealIdsChunked(mealIds)
            .groupBy({ it.meal_id }, ::toComponent)
        val photosByMealId = queries.selectPhotosByMealIdsChunked(mealIds)
            .groupBy({ it.meal_id }, { it.photo_ref })
        return rows.map { row ->
            toMealReading(row, componentsByMealId[row.id].orEmpty(), photosByMealId[row.id].orEmpty())
        }
    }

    fun componentsFor(mealId: String): List<MealComponent> =
        queries.selectComponentsByMealId(mealId).executeAsList().map(::toComponent)

    fun photosFor(mealId: String): List<String> =
        queries.selectPhotosByMealIds(listOf(mealId)).executeAsList().map { it.photo_ref }

    fun toMealReading(row: Meal, components: List<MealComponent>, photoRefs: List<String>): MealReading = MealReading(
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
        photoRefs = photoRefs,
    )

    fun toComponent(row: Meal_component): MealComponent = MealComponentColumns(
        name = row.name,
        unitCode = row.unit_code,
        quantity = row.quantity,
        gramsPerUnit = row.grams_per_unit,
        texture = row.texture,
        isDish = row.is_dish != 0L,
        macroSource = row.macro_source,
        carbsG = row.carbs_g,
        proteinG = row.protein_g,
        fatG = row.fat_g,
        sugarsShare = row.sugars_share,
    ).toComponent()

    fun toSearchedComponent(row: SearchComponents): MealComponent = MealComponentColumns(
        name = row.name,
        unitCode = row.unit_code,
        quantity = row.quantity,
        gramsPerUnit = row.grams_per_unit,
        texture = row.texture,
        isDish = row.is_dish != 0L,
        macroSource = row.macro_source,
        carbsG = row.carbs_g,
        proteinG = row.protein_g,
        fatG = row.fat_g,
        sugarsShare = row.sugars_share,
    ).toComponent()

    private fun toDuration(minutes: Long): MealDuration? =
        if (minutes in 0L..Int.MAX_VALUE.toLong()) MealDuration.fromMinutes(minutes.toInt()) else null
}

internal const val MEAL_COMPONENT_LOAD_CHUNK_SIZE = 500

/** Keeps each component query within SQLite's bind-variable limit (docs/specs/0003-core-data.md). */
internal fun MealQueries.selectComponentsByMealIdsChunked(mealIds: List<String>): List<Meal_component> =
    mealIds.chunked(MEAL_COMPONENT_LOAD_CHUNK_SIZE).flatMap { chunk ->
        selectComponentsByMealIds(chunk).executeAsList()
    }

/** Photo rows of the given meals in `(meal_id, ordinal)` order, chunked like components. */
internal fun MealQueries.selectPhotosByMealIdsChunked(mealIds: List<String>): List<Meal_photo> =
    mealIds.chunked(MEAL_COMPONENT_LOAD_CHUNK_SIZE).flatMap { chunk ->
        selectPhotosByMealIds(chunk).executeAsList()
    }

/** Writes the meal's photo list with ordinals in capture order; the cover is ordinal 0. */
internal fun MealQueries.insertPhotos(reading: MealReading) {
    reading.photoRefs.forEachIndexed { ordinal, ref ->
        insertPhoto(meal_id = reading.id, ordinal = ordinal.toLong(), photo_ref = ref)
    }
}
