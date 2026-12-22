package com.ddiary.ui.screen.history

import com.ddiary.ui.photo.MealPhotoThumbnailSource

/** Callbacks History forwards to its state holder. */
data class HistoryActions(
    val onRetryLoad: () -> Unit,
    val onLoadEarlier: () -> Unit,
    val onSearchQueryChanged: (String) -> Unit,
    /** The "Show air shots" chip; display only. */
    val onShowAirShotsChanged: (Boolean) -> Unit = {},
    /** Previews of the meal cover photos on the rows; a render helper, null where the app has no photo wiring. */
    val photoThumbnails: MealPhotoThumbnailSource? = null,
    /** Rows of activity sessions are tappable only where the app wires the composer form; null keeps them inert. */
    val activity: HistoryActivityActions? = null,
)
