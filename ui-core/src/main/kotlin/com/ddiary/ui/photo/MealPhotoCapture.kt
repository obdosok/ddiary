package com.ddiary.ui.photo

/** The capture step behind the form's photo buttons: decode, scale, re-encode as JPEG, delete the temp file. */
interface MealPhotoCapture {
    /** Never throws except for cancellation; a temporary [source] is deleted on every path. */
    suspend fun capture(source: PhotoSource): PhotoCaptureResult

    /** Deletes a temporary [source] that was not read, for example a cancelled camera. */
    suspend fun discard(source: PhotoSource)

    companion object {
        /** The long edge sent to the model and kept on disk (T04.33). */
        const val MAX_LONG_EDGE = 1568
    }
}
