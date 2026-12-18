package com.ddiary.data

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DirectoryPhotoFilesTest {
    private val root = Files.createTempDirectory("photos").toFile()
    private val directory = File(root, "meal-photos")
    private val files = DirectoryPhotoFiles(directory)

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun writesCreateTheDirectoryAndReadBackWithoutLeavingATempFile() {
        files.write("a.jpg", byteArrayOf(1, 2, 3))

        assertContentEquals(byteArrayOf(1, 2, 3), files.read("a.jpg"))
        assertEquals(listOf("a.jpg"), directory.list()?.toList())
    }

    @Test
    fun aSecondWriteReplacesTheFile() {
        files.write("a.jpg", byteArrayOf(1))
        files.write("a.jpg", byteArrayOf(2, 2))

        assertContentEquals(byteArrayOf(2, 2), files.read("a.jpg"))
    }

    @Test
    fun readOfAMissingFileAndListOfAMissingDirectoryAreEmpty() {
        assertNull(files.read("none.jpg"))
        assertTrue(files.list().isEmpty())
    }

    @Test
    fun deleteIsIdempotentAndListReportsNameAndTimeWithoutTempFiles() {
        files.write("a.jpg", byteArrayOf(1))
        File(directory, "b.jpg.tmp").writeBytes(byteArrayOf(1))

        val listed = files.list()
        files.delete("a.jpg")
        files.delete("a.jpg")

        assertEquals(listOf("a.jpg"), listed.map { it.name })
        assertTrue(listed.single().modifiedAtMs > 0)
        assertTrue(files.list().isEmpty())
    }

    @Test
    fun ioFailureBecomesAPhotoStorageException() {
        val blocker = File(root, "blocker").also { it.writeText("a file where the parent directory should be") }
        val blocked = DirectoryPhotoFiles(File(blocker, "meal-photos"))

        assertFailsWith<PhotoStorageException> { blocked.write("a.jpg", byteArrayOf(1)) }
    }
}
