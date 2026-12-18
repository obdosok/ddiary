package com.ddiary.diary

/** Why a [MealPhotoStore] call failed; no file name, path, or image data travels with it. */
enum class PhotoStoreError {
    /** The bytes are over [MealPhotoStore.MAX_BYTES] or do not start with the JPEG marker. */
    INVALID_IMAGE,
    STORAGE_FAILED,
    UNEXPECTED,
}
