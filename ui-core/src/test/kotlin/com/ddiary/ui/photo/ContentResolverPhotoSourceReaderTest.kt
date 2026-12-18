package com.ddiary.ui.photo

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** The size cap of the source read and the best-effort temp file delete. */
@RunWith(RobolectricTestRunner::class)
class ContentResolverPhotoSourceReaderTest {
    private val source = PhotoSource("content://cache/capture.jpg", temporary = true)

    /** A real provider behind the resolver, serving [bytes] from a temp file. */
    class PhotoProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
            val file = File.createTempFile("photo", ".bin").apply {
                deleteOnExit()
                writeBytes(bytes)
            }
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            return AssetFileDescriptor(pfd, 0, reportedLength)
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
            deleted += uri
            return 1
        }

        override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int = 0

        companion object {
            var bytes = ByteArray(0)
            var reportedLength = 0L
            val deleted = mutableListOf<Uri>()
        }
    }

    private fun readerFor(bytes: ByteArray, reportedLength: Long): ContentResolverPhotoSourceReader {
        PhotoProvider.bytes = bytes
        PhotoProvider.reportedLength = reportedLength
        PhotoProvider.deleted.clear()
        Robolectric.buildContentProvider(PhotoProvider::class.java).create("cache")
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ContentResolverPhotoSourceReader(context.contentResolver)
    }

    @Test
    fun aSourceWithAReportedLengthIsReadWhole() {
        val bytes = ByteArray(300_000) { it.toByte() }

        val read = readerFor(bytes, bytes.size.toLong()).read(source, 1_000_000)

        assertContentEquals(bytes, read)
    }

    @Test
    fun aSourceOverTheCapIsRefusedByItsReportedLength() {
        val bytes = ByteArray(2_000)

        assertNull(readerFor(bytes, 2_000).read(source, 1_999))
    }

    @Test
    fun aStreamOfUnknownLengthIsReadInChunksAndRefusedOverTheCap() {
        val bytes = ByteArray(600_000) { (it % 251).toByte() }
        val reader = readerFor(bytes, 1)

        assertContentEquals(bytes, reader.readBounded(ByteArrayInputStream(bytes), bytes.size))
        assertNull(reader.readBounded(ByteArrayInputStream(bytes), bytes.size - 1))
        assertContentEquals(ByteArray(0), reader.readBounded(ByteArrayInputStream(ByteArray(0)), 10))
    }

    @Test
    fun onlyATemporarySourceIsDeleted() {
        val reader = readerFor(ByteArray(1), 1)

        reader.discard(PhotoSource("content://picker/1", temporary = false))
        assertEquals(0, PhotoProvider.deleted.size)
        reader.discard(source)
        assertEquals(1, PhotoProvider.deleted.size)
    }
}
