package com.ddiary.ui.photo

import android.content.ContentResolver
import android.net.Uri
import java.io.InputStream

/**
 * Reads a source into one array. When the provider reports the length (the app's `FileProvider` and the system
 * picker do) the array is allocated exactly once, so the peak is one copy of the source; only a provider that
 * reports no length falls back to chunks plus one final copy, about twice the source, which the caller's cap bounds.
 */
class ContentResolverPhotoSourceReader(private val resolver: ContentResolver) : PhotoSourceReader {
    override fun read(source: PhotoSource, maxBytes: Int): ByteArray? {
        val uri = Uri.parse(source.uri)
        val length = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: UNKNOWN_LENGTH
        if (length > maxBytes) return null
        return resolver.openInputStream(uri)?.use {
            if (length > 0) readExactly(it, length.toInt()) else readBounded(it, maxBytes)
        }
    }

    override fun discard(source: PhotoSource) {
        // The cache file belongs to the app's own FileProvider; the delete is best effort because the system clears
        // the cache folder anyway.
        if (source.temporary) resolver.delete(Uri.parse(source.uri), null, null)
    }

    /** The reported [length] is trusted for the allocation only; a longer or shorter stream is refused. */
    private fun readExactly(input: InputStream, length: Int): ByteArray? {
        val bytes = ByteArray(length)
        var filled = 0
        while (filled < length) {
            val read = input.read(bytes, filled, length - filled)
            if (read < 0) return null
            filled += read
        }
        return if (input.read() < 0) bytes else null
    }

    internal fun readBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val chunks = ArrayList<ByteArray>()
        var total = 0
        while (true) {
            val chunk = ByteArray(CHUNK_BYTES)
            var filled = 0
            while (filled < CHUNK_BYTES) {
                val read = input.read(chunk, filled, CHUNK_BYTES - filled)
                if (read < 0) break
                filled += read
            }
            total += filled
            if (total > maxBytes) return null
            if (filled > 0) chunks += chunk
            if (filled < CHUNK_BYTES) return join(chunks, total)
        }
    }

    private fun join(chunks: List<ByteArray>, total: Int): ByteArray {
        val bytes = ByteArray(total)
        chunks.forEachIndexed { index, chunk ->
            System.arraycopy(chunk, 0, bytes, index * CHUNK_BYTES, minOf(CHUNK_BYTES, total - index * CHUNK_BYTES))
        }
        return bytes
    }

    private companion object {
        const val CHUNK_BYTES = 256 * 1024
        const val UNKNOWN_LENGTH = -1L
    }
}
