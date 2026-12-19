package com.ddiary.cgmdirect

import java.io.File
import java.io.IOException

/** [Oop2PinStore] in one file of [directory]; pass the app's `noBackupFilesDir`. */
class FileOop2PinStore(directory: File) : Oop2PinStore {
    private val file = File(directory, "oop2-pin.txt")

    @Throws(IOException::class)
    override fun pinned(): String? = if (file.exists()) file.readText(Charsets.UTF_8).trim().ifEmpty { null } else null

    @Throws(IOException::class)
    override fun pin(digest: String) = writeAtomically(file, digest.toByteArray(Charsets.UTF_8))
}
