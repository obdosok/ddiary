package com.ddiary.diary

import com.ddiary.common.TraceId

/**
 * Port for meal photos kept as private files referenced from the meal row (architecture 4.6; spec 3.2;
 * docs/specs/0004-diary.md). The input is the already re-encoded JPEG of the capture step; every call
 * takes the caller's [TraceId] for the redacted failure log (ADR 0008).
 */
interface MealPhotoStore {
    /** Stores [bytes] under a fresh ref; [PhotoStoreError.INVALID_IMAGE] when oversized or not a JPEG. */
    suspend fun save(bytes: ByteArray, traceId: TraceId): PhotoStoreResult<PhotoRef>

    /** The stored bytes, or `null` when no file has that ref. */
    suspend fun read(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<ByteArray?>

    /** Deletes the file; a missing file is a success. */
    suspend fun delete(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<Unit>

    suspend fun listRefs(traceId: TraceId): PhotoStoreResult<List<StoredPhoto>>

    companion object {
        /**
         * The same limit as `LlmImage.MAX_BYTES` (docs/specs/0002-meal-ai.md); `:diary` cannot see `:llm`,
         * so the value is repeated here.
         */
        const val MAX_BYTES = 3_670_016

        /** True when [bytes] fit [MAX_BYTES] and start with the JPEG SOI marker `FF D8 FF`. */
        fun isAcceptableJpeg(bytes: ByteArray): Boolean =
            bytes.size in JPEG_MARKER.size..MAX_BYTES &&
                JPEG_MARKER.indices.all { bytes[it] == JPEG_MARKER[it] }

        private val JPEG_MARKER = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    }
}
