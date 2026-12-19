package com.ddiary.cgmdirect

private const val PATCH_INFO_SIZE = 6
private const val FAMILY_BYTE = 2
private const val REGION_BYTE = 3
private const val FAMILY_LIBRE2 = 0x30
private const val FAMILY_LIBRE2_PLUS = 0x31
private const val REGION_EU = 0x01
private const val OOP2_SUBSTITUTE_BYTE0 = 0x7F
private const val OOP2_SUBSTITUTE_BYTE1 = 0x0E

/** Bytes 0–2 of the patch info as 24-bit values that OOP2 recognises (spec 0008 item 10). */
private const val ID_LIBRE2_9D = 0x9D0830
private const val ID_LIBRE2_C5 = 0xC50930
private const val ID_LIBRE2_7F = 0x7F0E30
private const val ID_PLUS_C6 = 0xC60931
private const val ID_PLUS_7F = 0x7F0E31

internal val OOP2_KNOWN_PATCH_IDS: Set<Int> = setOf(ID_LIBRE2_9D, ID_LIBRE2_C5, ID_LIBRE2_7F, ID_PLUS_C6, ID_PLUS_7F)

/** The 6-byte patch info of a sensor (spec 0008 items 1, 9, 10). */
class PatchInfo(bytes: ByteArray) {
    private val raw: ByteArray

    init {
        require(bytes.size == PATCH_INFO_SIZE) { "patch info must be $PATCH_INFO_SIZE bytes, was ${bytes.size}" }
        raw = bytes.copyOf()
    }

    val family: SensorFamily = when (raw[FAMILY_BYTE].toUnsigned()) {
        FAMILY_LIBRE2 -> SensorFamily.Libre2
        FAMILY_LIBRE2_PLUS -> SensorFamily.Libre2Plus
        else -> SensorFamily.Unsupported
    }

    val region: SensorRegion =
        if (raw[REGION_BYTE].toUnsigned() == REGION_EU) SensorRegion.Eu else SensorRegion.Other

    val isSupported: Boolean get() = family != SensorFamily.Unsupported

    /** A copy of the original bytes. */
    fun bytes(): ByteArray = raw.copyOf()

    /**
     * Patch info to send to OOP2: only an unknown first-generation EU id gets bytes 0–1 replaced
     * by `7F 0E`; everything else is the original bytes. The original is never mutated.
     */
    fun forOop2(): ByteArray {
        val copy = raw.copyOf()
        if (family == SensorFamily.Libre2 && region == SensorRegion.Eu && idKey() !in OOP2_KNOWN_PATCH_IDS) {
            copy[0] = OOP2_SUBSTITUTE_BYTE0.toByte()
            copy[1] = OOP2_SUBSTITUTE_BYTE1.toByte()
        }
        return copy
    }

    private fun idKey(): Int = (raw[0].toUnsigned() shl (2 * Byte.SIZE_BITS)) or
        (raw[1].toUnsigned() shl Byte.SIZE_BITS) or raw[FAMILY_BYTE].toUnsigned()
}
