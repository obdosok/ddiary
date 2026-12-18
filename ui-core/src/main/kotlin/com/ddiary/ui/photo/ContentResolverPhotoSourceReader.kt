package com.ddiary.ui.photo

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream

class ContentResolverPhotoSourceReader(private val resolver: ContentResolver) : PhotoSourceReader {
    override fun read(source: PhotoSource, maxBytes: Int): ByteArray? =
        resolver.openInputStream(Uri.parse(source.uri))?.use { readBounded(it, maxBytes) }

    override fun discard(source: PhotoSource) {
        // The cache file belongs to the app's own FileProvider; the delete is best effort because the system clears
        // the cache folder anyway.
        if (source.temporary) resolver.delete(Uri.parse(source.uri), null, null)
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val BUFFER_BYTES = 16 * 1024
    }
}
