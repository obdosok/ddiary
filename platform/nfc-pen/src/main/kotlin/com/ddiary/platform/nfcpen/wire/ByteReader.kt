package com.ddiary.platform.nfcpen.wire

/** Bounds-checked big-endian reader over untrusted bytes; reads return null instead of throwing (spec 0005 5.1). */
internal class ByteReader(private val bytes: ByteArray) {
    var position: Int = 0
        private set

    val remaining: Int
        get() = bytes.size - position

    fun readU8(): Int? {
        if (remaining < 1) return null
        val value = bytes[position].toInt() and BYTE_MASK
        position += 1
        return value
    }

    fun readU16(): Int? {
        if (remaining < U16_SIZE) return null
        val high = (bytes[position].toInt() and BYTE_MASK) shl BYTE_BITS
        val low = bytes[position + 1].toInt() and BYTE_MASK
        val value = high or low
        position += U16_SIZE
        return value
    }

    fun readU32(): Long? {
        if (remaining < U32_SIZE) return null
        var value = 0L
        for (index in 0 until U32_SIZE) {
            value = (value shl BYTE_BITS) or (bytes[position + index].toLong() and BYTE_MASK.toLong())
        }
        position += U32_SIZE
        return value
    }

    fun readBytes(count: Int): ByteArray? {
        if (count < 0 || remaining < count) return null
        val value = bytes.copyOfRange(position, position + count)
        position += count
        return value
    }

    fun readLengthPrefixed(): ByteArray? {
        val length = readU16() ?: return null
        return readBytes(length)
    }

    fun skip(count: Int): Boolean {
        if (count < 0 || remaining < count) return false
        position += count
        return true
    }

    private companion object {
        private const val BYTE_MASK = 0xFF
        private const val BYTE_BITS = 8
        private const val U16_SIZE = 2
        private const val U32_SIZE = 4
    }
}
