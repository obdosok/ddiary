package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class Libre2CommandsTest {
    @Test
    fun patchInfoFrameCarriesTheManufacturerByteOfTheTagId() {
        assertContentEquals(byteArrayOf(0x02, 0xA1.toByte(), 0x07), Libre2Commands.patchInfo(TAG_ID))
    }

    @Test
    fun readBlocksFrameCountsMinusOne() {
        assertContentEquals(byteArrayOf(0x02, 0x23, 12, 2), Libre2Commands.readBlocks(12, 3))
    }

    @Test
    fun enableFrameIsThePatchInfoFramePlusUnlock() {
        val frame = Libre2Commands.enableStreaming(TAG_ID, byteArrayOf(9, 8, 7))
        assertContentEquals(byteArrayOf(0x02, 0xA1.toByte(), 0x07, 9, 8, 7), frame)
    }

    @Test
    fun patchInfoReplyNeedsStatusZeroAndSixBytes() {
        assertNotNull(Libre2Commands.parsePatchInfo(byteArrayOf(0) + PATCH_BYTES))
        assertNull(Libre2Commands.parsePatchInfo(byteArrayOf(1) + PATCH_BYTES))
        assertNull(Libre2Commands.parsePatchInfo(byteArrayOf(0, 1, 2)))
    }

    @Test
    fun blocksReplyNeedsStatusZeroAndExactLength() {
        assertEquals(16, Libre2Commands.parseBlocks(ByteArray(17), 2)?.size)
        assertNull(Libre2Commands.parseBlocks(ByteArray(16), 2))
        assertNull(Libre2Commands.parseBlocks(byteArrayOf(1) + ByteArray(16), 2))
    }

    @Test
    fun macReplyIsReversed() {
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6), Libre2Commands.parseMac(byteArrayOf(0, 6, 5, 4, 3, 2, 1)))
        assertNull(Libre2Commands.parseMac(byteArrayOf(1, 6, 5, 4, 3, 2, 1)))
        assertNull(Libre2Commands.parseMac(byteArrayOf(0, 6, 5)))
    }
}
