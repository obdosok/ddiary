package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealReading
import com.ddiary.diary.PhotoRef

/**
 * Builds the form state of a stored manual meal. Components keep their exact doubles, so saving an
 * untouched editor writes the stored values back and the opening copy makes it not dirty.
 */
internal fun MealFormController.prefill(reading: MealReading): MealFormUiState {
    val drafts = reading.meal.components.map { it.toDraft(key = nextKey++, formatter = environment.formatter) }
    val photos = reading.photoRefs.mapNotNull(PhotoRef::parse)
    return MealFormUiState(
        description = reading.meal.text,
        components = drafts,
        portionFactor = reading.meal.portionFactor,
        duration = reading.meal.duration,
        openingDescription = reading.meal.text,
        openingComponents = drafts,
        openingPortionFactor = reading.meal.portionFactor,
        openingDuration = reading.meal.duration,
        photos = photos,
        openingPhotos = photos,
        // A title-only meal (D182) opens with its title in the field, ready for components.
        search = if (drafts.isEmpty()) MealSearchState(query = reading.meal.text) else MealSearchState(),
    )
}
