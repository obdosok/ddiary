package com.ddiary.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** [PhotoFiles] over one app-private directory; the directory is created on first write. */
internal class DirectoryPhotoFiles(private val directory: File) : PhotoFiles {
    override fun write(name: String, bytes: ByteArray) = io {
        directory.mkdirs()
        val temp = File(directory, "$name$TEMP_SUFFIX")
        try {
            temp.writeBytes(bytes)
            Files.move(
                temp.toPath(),
                File(directory, name).toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            Files.deleteIfExists(temp.toPath())
        }
        Unit
    }

    override fun read(name: String): ByteArray? = io {
        val file = File(directory, name)
        if (file.isFile) file.readBytes() else null
    }

    override fun delete(name: String) = io {
        Files.deleteIfExists(File(directory, name).toPath())
        Unit
    }

    override fun list(): List<PhotoFileInfo> = io {
        directory.listFiles().orEmpty()
            .filter { it.isFile && !it.name.endsWith(TEMP_SUFFIX) }
            .map { PhotoFileInfo(it.name, it.lastModified()) }
    }

    private inline fun <T> io(block: () -> T): T =
        try {
            block()
        } catch (error: IOException) {
            throw PhotoStorageException(error)
        }

    private companion object {
        const val TEMP_SUFFIX = ".tmp"
    }
}
