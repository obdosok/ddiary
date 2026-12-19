package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class NdefFileCommandsTest {
    @Test
    fun readsAndParsesNlen() {
        assertContentEquals(hex("00 B0 00 00 02"), NdefFileCommands.readNlenCommand())
        assertEquals(0x000A, NdefFileCommands.parseNlen(hex("00 0A")))
        assertEquals(0, NdefFileCommands.parseNlen(hex("00 00")))
        assertNull(NdefFileCommands.parseNlen(ByteArray(0)))
        assertNull(NdefFileCommands.parseNlen(hex("00")))
        assertNull(NdefFileCommands.parseNlen(hex("00 0A 00")))
    }

    @Test
    fun readsZeroLengthMessageWithoutCommands() {
        assertEquals(emptyList(), NdefFileCommands.readMessage(0, 59))
    }

    @Test
    fun chunksReadsAtMleBoundary() {
        assertCommands(listOf("00 B0 00 02 08"), NdefFileCommands.readMessage(8, 8))
        assertCommands(listOf("00 B0 00 02 08", "00 B0 00 0A 01"), NdefFileCommands.readMessage(9, 8))
    }

    @Test
    fun capsReadChunksAt255() {
        assertCommands(listOf("00 B0 00 02 FF", "00 B0 01 01 01"), NdefFileCommands.readMessage(256, 512))
    }

    @Test
    fun writesSingleUpdateAtMlcBoundary() {
        val message = hex("01 02 03 04 05 06")
        val commands = NdefFileCommands.writeMessage(message, 8)
        assertEquals(1, commands.size)
        assertContentEquals(hex("00 D6 00 00 08 00 06 01 02 03 04 05 06"), commands.single())
    }

    @Test
    fun writesMultiCommandSequenceOneOverMlcBoundary() {
        val message = hex("01 02 03 04 05 06 07")
        val commands = NdefFileCommands.writeMessage(message, 8)
        assertCommands(
            listOf(
                "00 D6 00 00 08 00 00 01 02 03 04 05 06",
                "00 D6 00 08 01 07",
                "00 D6 00 00 02 00 07",
            ),
            commands,
        )
    }

    private fun assertCommands(expected: List<String>, actual: List<ByteArray>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (vector, command) ->
            assertContentEquals(hex(vector), command)
        }
    }

    @Test
    fun capsWriteChunksAt255AndUsesMlcMinusTwoForTheFirstChunk() {
        val message = ByteArray(254) { index -> index.toByte() }
        val commands = NdefFileCommands.writeMessage(message, 300)
        assertEquals(3, commands.size)
        assertEquals(260, commands[0].size)
        assertEquals(0xFF, commands[0][4].toInt() and 0xFF)
        assertEquals(0x0000, ((commands[0][2].toInt() and 0xFF) shl 8) or (commands[0][3].toInt() and 0xFF))
        assertEquals(0x00, commands[0][5].toInt() and 0xFF)
        assertEquals(0x00, commands[0][6].toInt() and 0xFF)
        assertEquals(0x00, commands[0][7].toInt() and 0xFF)
        assertContentEquals(hex("00 D6 00 FF 01 FD"), commands[1])
        assertContentEquals(hex("00 D6 00 00 02 00 FE"), commands[2])
    }

    @Test
    fun writesAcknowledgementRecordAsOneUpdate() {
        val commands = NdefFileCommands.writeMessage(PhdRecord.acknowledgement(), 59)
        assertEquals(1, commands.size)
        assertContentEquals(hex("00 D6 00 00 05 00 03 D0 00 00"), commands.single())
    }

    @Test
    fun rejectsInvalidSizesAndMessages() {
        assertFailsWith<IllegalArgumentException> { NdefFileCommands.readMessage(1, 0) }
        assertFailsWith<IllegalArgumentException> { NdefFileCommands.readMessage(0x10000, 59) }
        assertFailsWith<IllegalArgumentException> { NdefFileCommands.readMessage(65535, 59) }
        assertFailsWith<IllegalArgumentException> { NdefFileCommands.writeMessage(ByteArray(0x10000), 59) }
        assertFailsWith<IllegalArgumentException> { NdefFileCommands.writeMessage(byteArrayOf(1), 1) }
    }
}
