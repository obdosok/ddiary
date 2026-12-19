package com.ddiary.platform.nfcpen.wire

import java.io.ByteArrayOutputStream

/** Big-endian builder for manager messages (spec 0005 5.1); values outside the field range are programming errors. */
internal class ByteWriter {
    private val out = ByteArrayOutputStream()

    fun u8(value: Int): ByteWriter {
        require(value in 0..BYTE_MASK) { "value does not fit u8" }
        out.write(value)
        return this
    }

    fun u16(value: Int): ByteWriter {
        require(value in 0..U16_MAX) { "value does not fit u16" }
        out.write(value ushr BYTE_BITS)
        out.write(value)
        return this
    }

    fun u32(value: Long): ByteWriter {
        require(value in 0..U32_MAX) { "value does not fit u32" }
        u16((value ushr U16_BITS).toInt())
        return u16((value and U16_MAX.toLong()).toInt())
    }

    fun bytes(value: ByteArray): ByteWriter {
        out.write(value)
        return this
    }

    fun lengthPrefixed(value: ByteArray): ByteWriter = u16(value.size).bytes(value)

    fun toByteArray(): ByteArray = out.toByteArray()

    private companion object {
        private const val BYTE_MASK = 0xFF
        private const val BYTE_BITS = 8
        private const val U16_BITS = 16
        private const val U16_MAX = 0xFFFF
        private const val U32_MAX = 0xFFFFFFFFL
    }
}
