package com.ddiary.ui.photo

/** Reads the bytes behind a [PhotoSource]; a seam so the capture step is testable without a content provider. */
interface PhotoSourceReader {
    /** The bytes, or `null` when the source is missing or larger than [maxBytes]. */
    fun read(source: PhotoSource, maxBytes: Int): ByteArray?

    /** Deletes the file behind a temporary [source]; other sources are left alone. */
    fun discard(source: PhotoSource)
}
