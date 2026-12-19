package com.ddiary.ui.screen.composer

import com.ddiary.diary.MAX_MEAL_PHOTOS

/** A request, a save or a photo read is running, so Save, Parse and photo changes wait (UI spec 0003 section 9). */
internal fun MealFormUiState.saveBlocked(): Boolean = ai.inFlight || isSaving || photoBusy || barcode.busy

internal fun MealFormUiState.canChangePhotos(): Boolean = !saveBlocked()

internal fun MealFormUiState.canAddPhoto(): Boolean = canChangePhotos() && photos.size < MAX_MEAL_PHOTOS

/** Nothing typed or parsed yet: a photo alone is the whole request. */
internal fun MealFormUiState.photoAlone(): Boolean = search.query.isBlank() && components.isEmpty() && !saveBlocked()
