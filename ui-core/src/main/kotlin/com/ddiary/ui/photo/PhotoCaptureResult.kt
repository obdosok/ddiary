package com.ddiary.ui.photo

sealed interface PhotoCaptureResult {
    /** A JPEG with its long edge at most [MealPhotoCapture.MAX_LONG_EDGE] px and no EXIF, within the store limit. */
    class Ready(val jpeg: ByteArray) : PhotoCaptureResult {
        override fun toString(): String = "Ready"
    }

    /** The image could not be read or re-encoded; [cause] is logged redacted by the caller. */
    class Unreadable(val cause: Throwable? = null) : PhotoCaptureResult {
        override fun toString(): String = "Unreadable"
    }
}
