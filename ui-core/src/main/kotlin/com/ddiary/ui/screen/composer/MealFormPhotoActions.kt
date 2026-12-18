package com.ddiary.ui.screen.composer

import com.ddiary.common.TraceId
import com.ddiary.diary.AiAvailability
import com.ddiary.diary.PhotoRef
import com.ddiary.ui.photo.PhotoSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The photo buttons are offered only where the app wired the photo collaborators (T04.33). */
internal val MealFormController.photosWired: Boolean get() = environment.photos != null

/**
 * A photo was taken or picked: it is re-encoded, stored and appended to the form. With AI ready and nothing typed or
 * added, it parses straight away; otherwise it is only attached (UI spec 0003 section 9).
 */
fun MealFormController.onPhotoPicked(source: PhotoSource) {
    val support = environment.photos ?: return
    if (!store.current().meal.canAddPhoto()) {
        environment.scope.launch { discardQuietly(source) }
        return
    }
    val startSession = session
    val startEpoch = closeEpoch
    store.updateMeal { it.copy(photoBusy = true, ai = it.ai.copy(error = null)) }
    environment.scope.launch {
        var ref: PhotoRef? = null
        try {
            ref = storePhoto(support, source, TraceId(environment.idGenerator.nextId()))
        } finally {
            if (startSession == session && startEpoch == closeEpoch) store.updateMeal { it.copy(photoBusy = false) }
        }
        if (startSession != session || startEpoch != closeEpoch) {
            ref?.let { forget(it) }
        } else {
            store.updateMeal { meal ->
                if (ref == null) {
                    meal.copy(ai = meal.ai.copy(error = MealAiFormError.PHOTO))
                } else {
                    meal.copy(photos = meal.photos + ref, saveErrorVisible = false)
                }
            }
            if (ref != null) parseStraightAway()
        }
    }
}

/** A camera that returned no picture: its temporary file is deleted. */
fun MealFormController.onPhotoDiscarded(source: PhotoSource) {
    environment.scope.launch { discardQuietly(source) }
}

/** No camera or picker could open; the form keeps its values and shows the photo error. */
fun MealFormController.onPhotoUnavailable() = edit { it.copy(ai = it.ai.copy(error = MealAiFormError.PHOTO)) }

/** "Remove photo": a photo added in this form is deleted from the store; a saved one goes when the meal is saved. */
fun MealFormController.onPhotoRemoved(ref: PhotoRef) {
    val meal = store.current().meal
    if (!meal.canChangePhotos() || ref !in meal.photos) return
    store.updateMeal { it.copy(photos = it.photos - ref, saveErrorVisible = false) }
    if (ref !in meal.openingPhotos) environment.scope.launch { forget(ref) }
}

private suspend fun MealFormController.parseStraightAway() {
    val support = environment.ai
    val meal = store.current().meal
    if (support != null && meal.photoAlone() && support.access.availability.first() == AiAvailability.Ready) {
        startAi(MealAiTurn(text = "", photos = meal.photos), agreedHost = null)
    }
}

