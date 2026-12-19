package com.ddiary.platform.nfcpen.wire

/** One 12-byte segment-data dose entry: relative time `u32`, units `u32`, flags `u32` (spec 0005 5.1). */
sealed interface PenDoseEntry {
    data class Decoded(
        val relativeSeconds: Long,
        val unitsTenths: Int,
        val flags: Long,
    ) : PenDoseEntry {
        val units: Double
            get() = unitsTenths / UNIT_SCALE
    }

    data class Rejected(val reason: Reason) : PenDoseEntry

    enum class Reason { WrongLength, InvalidUnits, NoValueSentinel, InvalidFlags }

    companion object {
        const val ENTRY_SIZE = 12
        private const val VALID_FLAGS = 0x08000000L
        private const val UNIT_EXPONENT_HIGH = 0xFF00
        private const val NO_VALUE_LOWER = 0xFFFF
        private const val LOWER_MASK = 0xFFFFL
        private const val UPPER_SHIFT = 16
        private const val UNIT_SCALE = 10.0

        fun parse(bytes: ByteArray): PenDoseEntry {
            if (bytes.size != ENTRY_SIZE) return Rejected(Reason.WrongLength)
            val reader = ByteReader(bytes)
            val relativeSeconds = reader.readU32() ?: 0L
            val rawUnits = reader.readU32() ?: 0L
            val flags = reader.readU32() ?: 0L
            val upper = ((rawUnits ushr UPPER_SHIFT) and LOWER_MASK).toInt()
            val lower = (rawUnits and LOWER_MASK).toInt()
            return when {
                upper != UNIT_EXPONENT_HIGH -> Rejected(Reason.InvalidUnits)
                lower == NO_VALUE_LOWER -> Rejected(Reason.NoValueSentinel)
                flags != VALID_FLAGS -> Rejected(Reason.InvalidFlags)
                else -> Decoded(relativeSeconds, lower, flags)
            }
        }
    }
}
