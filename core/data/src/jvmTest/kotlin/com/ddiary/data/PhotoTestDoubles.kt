package com.ddiary.data

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger

internal class PhotoTestClock(var epochMs: Long) : Clock {
    override fun nowUtcEpochMs(): Long = epochMs

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class PhotoTestLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

internal class PhotoTestIds : IdGenerator {
    private var next = 0

    override fun nextId(): String = "00000000-0000-4000-8000-" + (++next).toString().padStart(12, '0')
}

/** In-memory [PhotoFiles] with a settable file time and an injectable failure. */
internal class MemoryPhotoFiles(private val clock: PhotoTestClock) : PhotoFiles {
    val files = linkedMapOf<String, Pair<ByteArray, Long>>()
    var failure: Throwable? = null

    override fun write(name: String, bytes: ByteArray) {
        failure?.let { throw it }
        files[name] = bytes.copyOf() to clock.epochMs
    }

    override fun read(name: String): ByteArray? {
        failure?.let { throw it }
        return files[name]?.first?.copyOf()
    }

    override fun delete(name: String) {
        failure?.let { throw it }
        files.remove(name)
    }

    override fun list(): List<PhotoFileInfo> {
        failure?.let { throw it }
        return files.map { (name, file) -> PhotoFileInfo(name, file.second, name.endsWith(".tmp")) }
    }
}
