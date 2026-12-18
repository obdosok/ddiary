package com.ddiary.data

/** One file in the private photo directory with its last-write time. */
internal data class PhotoFileInfo(val name: String, val modifiedAtMs: Long)

/** An I/O failure of [PhotoFiles]; the platform implementation wraps its own exception here. */
internal class PhotoStorageException(cause: Throwable) : Exception("Photo storage failure", cause)

/**
 * The platform file operations behind [FileMealPhotoStore], over one private directory
 * (docs/specs/0003-core-data.md). Names are already validated `PhotoRef` values, never paths;
 * implementations throw [PhotoStorageException] for I/O failures.
 */
internal interface PhotoFiles {
    /** Writes [bytes] so that readers see either no file or the whole file (temp file, then rename). */
    fun write(name: String, bytes: ByteArray)

    fun read(name: String): ByteArray?

    /** A missing file is not an error. */
    fun delete(name: String)

    fun list(): List<PhotoFileInfo>
}
