package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PenDoseEntryTest {
    @Test
    fun decodesWholeUnits() {
        val decoded = assertIs<PenDoseEntry.Decoded>(
            PenDoseEntry.parse(hex("00 00 01 00 FF 00 00 28 08 00 00 00")),
        )
        assertEquals(256L, decoded.relativeSeconds)
        assertEquals(40, decoded.unitsTenths)
        assertEquals(4.0, decoded.units)
        assertEquals(0x08000000L, decoded.flags)
    }

    @Test
    fun decodesHalfUnitsExactly() {
        val decoded = assertIs<PenDoseEntry.Decoded>(
            PenDoseEntry.parse(hex("00 00 02 34 FF 00 00 2D 08 00 00 00")),
        )
        assertEquals(0x0234L, decoded.relativeSeconds)
        assertEquals(45, decoded.unitsTenths)
        assertEquals(4.5, decoded.units)
    }

    @Test
    fun decodesTheWholeU32TimeRange() {
        val decoded = assertIs<PenDoseEntry.Decoded>(
            PenDoseEntry.parse(hex("FF FF FF FF FF 00 00 01 08 00 00 00")),
        )
        assertEquals(0xFFFFFFFFL, decoded.relativeSeconds)
        assertEquals(0.1, decoded.units, 0.0)
    }

    @Test
    fun rejectsTheNoValueSentinel() {
        assertEquals(
            PenDoseEntry.Rejected(PenDoseEntry.Reason.NoValueSentinel),
            PenDoseEntry.parse(hex("00 00 01 00 FF 00 FF FF 08 00 00 00")),
        )
    }

    @Test
    fun rejectsANonFF00UpperHalf() {
        for (units in listOf("FE 00 00 28", "FF 01 00 28", "00 00 00 28", "FF FF 00 28")) {
            assertEquals(
                PenDoseEntry.Rejected(PenDoseEntry.Reason.InvalidUnits),
                PenDoseEntry.parse(hex("00 00 01 00 $units 08 00 00 00")),
            )
        }
    }

    @Test
    fun rejectsAnyFlagWordOtherThanTheValidDoseFlag() {
        for (flags in listOf("00 00 00 00", "08 00 00 01", "10 00 00 00")) {
            assertEquals(
                PenDoseEntry.Rejected(PenDoseEntry.Reason.InvalidFlags),
                PenDoseEntry.parse(hex("00 00 01 00 FF 00 00 28 $flags")),
            )
        }
    }

    @Test
    fun rejectsWrongLengthAndEveryPrefixWithoutThrowing() {
        val valid = hex("00 00 01 00 FF 00 00 28 08 00 00 00")
        assertEquals(PenDoseEntry.Rejected(PenDoseEntry.Reason.WrongLength), PenDoseEntry.parse(ByteArray(0)))
        assertEquals(
            PenDoseEntry.Rejected(PenDoseEntry.Reason.WrongLength),
            PenDoseEntry.parse(valid.copyOf(13)),
        )
        for (cut in 0 until valid.size) {
            assertIs<PenDoseEntry.Rejected>(PenDoseEntry.parse(valid.copyOf(cut)))
        }
    }
}
