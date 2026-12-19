package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class PhdRecordTest {
    @Test
    fun encodesHandBuiltRecords() {
        assertContentEquals(hex("D1 03 01 50 48 44 80"), PhdRecord.encode(0, ByteArray(0)))
        assertContentEquals(
            hex("D1 03 03 50 48 44 8F AA BB"),
            PhdRecord.encode(15, hex("AA BB")),
        )
    }

    @Test
    fun parsesApduLessRecordWithEmptyInnerPart() {
        val parsed = assertIs<PhdRecord.Decoded>(PhdRecord.parse(hex("D1 03 01 50 48 44 80")))
        assertEquals(0, parsed.sequence)
        assertContentEquals(ByteArray(0), parsed.inner)
    }

    @Test
    fun roundTripsEverySequenceNibble() {
        for (sequence in 0..15) {
            val inner = hex("12 34")
            val parsed = assertIs<PhdRecord.Decoded>(PhdRecord.parse(PhdRecord.encode(sequence, inner)))
            assertEquals(sequence, parsed.sequence)
            assertContentEquals(inner, parsed.inner)
        }
    }

    @Test
    fun parsesRecordWithIlBitAndId() {
        val parsed = assertIs<PhdRecord.Decoded>(
            PhdRecord.parse(hex("D9 03 03 02 50 48 44 11 22 85 AA BB")),
        )
        assertEquals(5, parsed.sequence)
        assertContentEquals(hex("AA BB"), parsed.inner)
    }

    @Test
    fun encodesEmptyAcknowledgementRecord() {
        assertContentEquals(hex("D0 00 00"), PhdRecord.acknowledgement())
    }

    @Test
    fun rejectsSequenceAndLengthOutsideEncodingBounds() {
        assertFailsWith<IllegalArgumentException> { PhdRecord.encode(-1, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { PhdRecord.encode(16, ByteArray(0)) }
        assertFailsWith<IllegalArgumentException> { PhdRecord.encode(0, ByteArray(255)) }
    }

    @Test
    fun rejectsMalformedRecords() {
        assertEquals(PhdRecord.Malformed(PhdRecord.Reason.TooShort), PhdRecord.parse(hex("D1 03")))
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.InvalidHeader),
            PhdRecord.parse(hex("C1 03 01 50 48 44 80")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.InvalidTypeLength),
            PhdRecord.parse(hex("D1 02 01 50 48 80")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.WrongType),
            PhdRecord.parse(hex("D1 03 01 41 42 43 80")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.LengthOverrun),
            PhdRecord.parse(hex("D1 03 05 50 48 44 80 AA")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.LengthOverrun),
            PhdRecord.parse(hex("D9 03 03 05 50 48 44 11 22 85 AA BB")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.TrailingBytes),
            PhdRecord.parse(hex("D1 03 01 50 48 44 80 00")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.InvalidPayloadLength),
            PhdRecord.parse(hex("D1 03 00 50 48 44")),
        )
        assertEquals(
            PhdRecord.Malformed(PhdRecord.Reason.InvalidSequenceByte, headerNibble = 4),
            PhdRecord.parse(hex("D1 03 01 50 48 44 40")),
        )
    }

    @Test
    fun rejectsEveryPrefixOfValidRecordsWithoutThrowing() {
        val records = listOf(
            PhdRecord.encode(3, hex("01 02 03")),
            hex("D9 03 03 02 50 48 44 11 22 85 AA BB"),
        )
        for (record in records) {
            for (cut in 0 until record.size) {
                assertIs<PhdRecord.Malformed>(PhdRecord.parse(record.copyOf(cut)))
            }
        }
    }

    @Test
    fun aPenRecordWithoutTheSequenceFlagIsDecoded() {
        val record = PhdRecord.parse(hex("D1 03 02 50 48 44 03 11")) as PhdRecord.Decoded
        assertEquals(3, record.sequence)
        assertEquals(listOf<Byte>(0x11), record.inner.toList())
    }
}
