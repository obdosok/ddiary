package com.ddiary.data

import com.ddiary.data.db.MealQueries
import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealReading
import com.ddiary.domain.meal.MealComponent

/**
 * Applies one revisioned meal import write against the meal tables; the repository runs the
 * batch in a single transaction (docs/specs/0003-core-data.md; D135). Components are replaced
 * atomically with their parent meal; imported meals normally carry none.
 */
internal class MealImportWriter(private val queries: MealQueries) {
    fun apply(write: MealImportWrite): Boolean = when (write) {
        is MealImportWrite.Active -> applyActive(write.reading)
        is MealImportWrite.Deleted -> applySourceDelete(write)
    }

    private fun applyActive(reading: MealReading): Boolean {
        val existing = reading.externalId?.let { externalId ->
            queries.selectBySourceAndExternalId(
                source = reading.source.value,
                external_id = externalId,
            ).executeAsOneOrNull()
        }
        return when {
            existing == null -> insertReading(reading)
            isIgnored(existing.deleted_by, existing.source_revision, reading.sourceRevision) -> false
            else -> {
                updateReading(existing.id, reading)
                true
            }
        }
    }

    private fun updateReading(id: String, reading: MealReading) {
        val meal = reading.meal
        queries.updateImported(
            id = id,
            timestamp_utc_ms = reading.eventTime.utcEpochMs,
            utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
            text = meal.text,
            portion_factor = reading.portionFactor,
            duration_minutes = reading.durationMinutes?.toLong(),
            photo_file_ref = reading.photoFileRef,
            reported_carbs_g = meal.reportedCarbsGrams,
            reported_protein_g = meal.reportedProteinGrams,
            reported_fat_g = meal.reportedFatGrams,
            carbs_source = meal.carbsSource?.code,
            analysis_text = meal.analysis,
            source_revision = reading.sourceRevision,
            updated_at_ms = reading.updatedAtMs,
        )
        queries.deleteComponents(id)
        insertComponents(id, meal.components)
    }

    private fun insertReading(reading: MealReading): Boolean {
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
            portion_factor = reading.portionFactor,
            duration_minutes = reading.durationMinutes?.toLong(),
            photo_file_ref = reading.photoFileRef,
            reported_carbs_g = meal.reportedCarbsGrams,
            reported_protein_g = meal.reportedProteinGrams,
            reported_fat_g = meal.reportedFatGrams,
            carbs_source = meal.carbsSource?.code,
            analysis_text = meal.analysis,
        )
        insertComponents(reading.id, meal.components)
        return true
    }

    private fun applySourceDelete(write: MealImportWrite.Deleted): Boolean {
        val existing = queries.selectBySourceAndExternalId(
            source = write.source.value,
            external_id = write.externalId,
        ).executeAsOneOrNull()
        return when {
            existing == null -> false
            isIgnored(existing.deleted_by, existing.source_revision, write.sourceRevision) -> false
            else -> {
                queries.applySourceDelete(
                    deleted_at_ms = write.deletedAtMs,
                    source_revision = write.sourceRevision,
                    updated_at_ms = write.updatedAtMs,
                    id = existing.id,
                )
                true
            }
        }
    }

    private fun insertComponents(mealId: String, components: List<MealComponent>) {
        components.forEachIndexed { index, component ->
            queries.insertComponent(
                meal_id = mealId,
                component_order = index.toLong(),
                name = component.name,
                unit_code = component.naturalUnit.code,
                quantity = component.unitCount,
                grams_per_unit = component.totalGrams?.let { it / component.unitCount },
                texture = null,
                is_dish = 0,
                macro_source = DEFAULT_MACRO_SOURCE,
                carbs_g = component.macrosPerUnit.carbsGrams,
                protein_g = component.macrosPerUnit.proteinGrams,
                fat_g = component.macrosPerUnit.fatGrams,
            )
        }
    }

    private fun isIgnored(deletedBy: String?, existingRevision: Long?, incomingRevision: Long?): Boolean =
        deletedBy == DELETED_BY_USER ||
            incomingRevision == null ||
            (existingRevision != null && incomingRevision <= existingRevision)

    private companion object {
        const val DELETED_BY_USER = "user"
        const val DEFAULT_MACRO_SOURCE = "manual"
    }
}
