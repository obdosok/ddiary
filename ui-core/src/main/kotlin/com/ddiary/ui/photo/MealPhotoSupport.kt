package com.ddiary.ui.photo

import com.ddiary.diary.MealPhotoStore

/** Photo collaborators of the meal form; absent while a build has no photo wiring (T04.33). */
class MealPhotoSupport(
    val store: MealPhotoStore,
    val capture: MealPhotoCapture,
    val thumbnails: MealPhotoThumbnailSource,
) {
    companion object {
        /** Appended to the application id for the `FileProvider` that shares the camera cache file. */
        const val FILE_AUTHORITY_SUFFIX = ".photos"

        /** The cache subfolder the camera writes into; the apps' `file_paths.xml` names exactly this. */
        const val CACHE_FOLDER = "meal-photos"
    }
}
