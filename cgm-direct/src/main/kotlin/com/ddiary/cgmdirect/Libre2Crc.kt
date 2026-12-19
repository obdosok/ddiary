package com.ddiary.cgmdirect

private const val POLYNOMIAL = 0x8408
private const val INITIAL = 0xFFFF
private const val CRC_BITS = 16
private const val CRC_BYTES = 2

/** CRC-16 of a FRAM region (spec 0008 item 5): reflected 0x8408, initial 0xFFFF, final bit reversal. */
internal object Libre2Crc {
    fun compute(data: ByteArray, from: Int, until: Int): Int {
        var crc = INITIAL
        for (i in from until until) {
            crc = crc xor data[i].toUnsigned()
            repeat(Byte.SIZE_BITS) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor POLYNOMIAL else crc ushr 1
            }
        }
        return reverseBits(crc)
    }

    /** True when the little-endian CRC in the region's first two bytes matches the rest of the region. */
    fun check(image: ByteArray, start: Int, size: Int): Boolean {
        val inRange = start >= 0 && size > CRC_BYTES && start + size <= image.size
        return inRange && image.unsignedLe16(start) == compute(image, start + CRC_BYTES, start + size)
    }

    /** Writes the CRC into the region's first two bytes; used to build test fixtures. */
    fun stamp(image: ByteArray, start: Int, size: Int) {
        val crc = compute(image, start + CRC_BYTES, start + size)
        image[start] = crc.toByte()
        image[start + 1] = (crc ushr Byte.SIZE_BITS).toByte()
    }

    private fun reverseBits(value: Int): Int {
        var result = 0
        for (bit in 0 until CRC_BITS) {
            if (value and (1 shl bit) != 0) result = result or (1 shl (CRC_BITS - 1 - bit))
        }
        return result
    }
}
