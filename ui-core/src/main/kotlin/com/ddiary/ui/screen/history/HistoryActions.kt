package com.ddiary.ui.screen.history

import com.ddiary.ui.photo.MealPhotoThumbnailSource

/** Callbacks History forwards to its state holder. */
data class HistoryActions(
    val onRetryLoad: () -> Unit,
    val onLoadEarlier: () -> Unit,
    val onSearchQueryChanged: (String) -> Unit,
    /** Previews of the meal cover photos on the rows; a render helper, null where the app has no photo wiring. */
    val photoThumbnails: MealPhotoThumbnailSource? = null,
)
