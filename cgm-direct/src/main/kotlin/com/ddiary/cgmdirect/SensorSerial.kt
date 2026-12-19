package com.ddiary.cgmdirect

private const val TAG_ID_SIZE = 8
private const val SERIAL_ID_BYTES = 6
private const val PADDED_BITS = 50
private const val GROUP_BITS = 5
private const val GROUP_COUNT = PADDED_BITS / GROUP_BITS
private const val GROUP_MASK = (1L shl GROUP_BITS) - 1
private const val SERIAL_ALPHABET = "0123456789ACDEFGHJKLMNPQRTUVWXYZ"

/** Printable sensor serial derived from the NFC tag ID (spec 0008 item 3). */
@JvmInline
value class SensorSerial(val value: String) {
    companion object {
        /**
         * Tag ID bytes 5 down to 0 form 48 bits, padded with zero bits to 50; each 5-bit group
         * (most significant first) indexes the alphabet; the serial is `0` plus the 10 characters.
         */
        fun fromTagId(tagId: ByteArray): SensorSerial {
            require(tagId.size == TAG_ID_SIZE) { "tag ID must be $TAG_ID_SIZE bytes, was ${tagId.size}" }
            var bits = 0L
            for (i in SERIAL_ID_BYTES - 1 downTo 0) {
                bits = (bits shl Byte.SIZE_BITS) or tagId[i].toUnsigned().toLong()
            }
            bits = bits shl (PADDED_BITS - SERIAL_ID_BYTES * Byte.SIZE_BITS)
            val chars = StringBuilder("0")
            for (group in GROUP_COUNT - 1 downTo 0) {
                chars.append(SERIAL_ALPHABET[((bits shr (group * GROUP_BITS)) and GROUP_MASK).toInt()])
            }
            return SensorSerial(chars.toString())
        }
    }
}
