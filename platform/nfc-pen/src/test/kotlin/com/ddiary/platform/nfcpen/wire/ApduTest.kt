package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class ApduTest {
    @Test
    fun encodesAllHeaderChoices() {
        for (choice in Apdu.Choice.entries) {
            val expected = byteArrayOf(
                (choice.code ushr 8).toByte(),
                choice.code.toByte(),
                0x00,
                0x00,
            )
            assertContentEquals(expected, Apdu.encode(choice, ByteArray(0)))
        }
        assertContentEquals(hex("E4 00 00 00"), Apdu.encode(Apdu.Choice.RLRQ, ByteArray(0)))
        assertContentEquals(
            hex("E3 00 00 04 00 03 4E 79"),
            Apdu.encode(Apdu.Choice.AARE, hex("00 03 4E 79")),
        )
    }

    @Test
    fun parsesAndRoundTripsChoices() {
        val decoded = assertIs<Apdu.Decoded>(Apdu.parse(hex("E3 00 00 04 00 03 4E 79")))
        assertEquals(Apdu.Choice.AARE, decoded.choice)
        assertContentEquals(hex("00 03 4E 79"), decoded.body)
        for (choice in Apdu.Choice.entries) {
            val body = hex("01 02 03")
            val roundTrip = assertIs<Apdu.Decoded>(Apdu.parse(Apdu.encode(choice, body)))
            assertEquals(choice, roundTrip.choice)
            assertContentEquals(body, roundTrip.body)
        }
    }

    @Test
    fun rejectsMalformedHeaders() {
        assertEquals(Apdu.Malformed(Apdu.Reason.TooShort), Apdu.parse(hex("E3 00")))
        assertEquals(Apdu.Malformed(Apdu.Reason.UnknownChoice), Apdu.parse(hex("99 00 00 00")))
        assertEquals(
            Apdu.Malformed(Apdu.Reason.LengthOverrun),
            Apdu.parse(hex("E3 00 00 05 00 03 4E 79")),
        )
        assertEquals(
            Apdu.Malformed(Apdu.Reason.TrailingBytes),
            Apdu.parse(hex("E3 00 00 03 00 03 4E 79")),
        )
        assertFailsWith<IllegalArgumentException> { Apdu.encode(Apdu.Choice.AARE, ByteArray(0x10000)) }
    }

    @Test
    fun rejectsEveryPrefixOfValidApduWithoutThrowing() {
        val valid = Apdu.encode(Apdu.Choice.PRST, hex("00 08 00 01 01 01 00 02 AA BB"))
        for (cut in 0 until valid.size) {
            assertIs<Apdu.Malformed>(Apdu.parse(valid.copyOf(cut)))
        }
    }
}
