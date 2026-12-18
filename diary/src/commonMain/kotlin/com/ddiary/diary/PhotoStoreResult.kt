package com.ddiary.diary

/** Typed outcome of a photo store call; a failure is logged once by the adapter and never thrown to the UI. */
sealed interface PhotoStoreResult<out T> {
    data class Success<out T>(val value: T) : PhotoStoreResult<T>

    data class Failure(val error: PhotoStoreError) : PhotoStoreResult<Nothing>
}
