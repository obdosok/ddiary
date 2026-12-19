package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PatchInfoTest {
    private fun patch(vararg b: Int) = PatchInfo(ByteArray(b.size) { b[it].toByte() })

    private fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test
    fun series303IsRoutedWithBytes0And1Replaced() {
        val info = patch(0x84, 0x0E, 0x30, 0x01, 0xAA, 0xBB)
        assertContentEquals(bytes(0x7F, 0x0E, 0x30, 0x01, 0xAA, 0xBB), info.forOop2())
        assertContentEquals(bytes(0x84, 0x0E, 0x30, 0x01, 0xAA, 0xBB), info.bytes())
    }

    @Test
    fun knownIdsPassUnchanged() {
        for (id in listOf(0x9D0830, 0xC50930, 0x7F0E30)) {
            val b = bytes(id shr 16, (id shr 8) and 0xFF, id and 0xFF, 0x01, 1, 2)
            assertContentEquals(b, PatchInfo(b).forOop2())
        }
        val first = patch(0xC5, 0x09, 0x30, 0x01, 0x11, 0x22)
        assertContentEquals(bytes(0xC5, 0x09, 0x30, 0x01, 0x11, 0x22), first.forOop2())
    }

    @Test
    fun plusIdsAreNeverRewritten() {
        assertContentEquals(bytes(0x84, 0x0E, 0x31, 0x01, 0, 0), patch(0x84, 0x0E, 0x31, 0x01, 0, 0).forOop2())
        assertContentEquals(bytes(0xC6, 0x09, 0x31, 0x01, 0, 0), patch(0xC6, 0x09, 0x31, 0x01, 0, 0).forOop2())
    }

    @Test
    fun nonEuRegionIsNeverRewritten() {
        assertContentEquals(bytes(0x84, 0x0E, 0x30, 0x02, 0, 0), patch(0x84, 0x0E, 0x30, 0x02, 0, 0).forOop2())
    }

    @Test
    fun familyAndRegionAreClassified() {
        assertEquals(SensorFamily.Libre2, patch(0, 0, 0x30, 1, 0, 0).family)
        assertEquals(SensorFamily.Libre2Plus, patch(0, 0, 0x31, 1, 0, 0).family)
        assertEquals(SensorFamily.Unsupported, patch(0, 0, 0x40, 1, 0, 0).family)
        assertEquals(SensorRegion.Eu, patch(0, 0, 0x30, 1, 0, 0).region)
        assertEquals(SensorRegion.Other, patch(0, 0, 0x30, 2, 0, 0).region)
        assertTrue(patch(0, 0, 0x30, 1, 0, 0).isSupported)
        assertFalse(patch(0, 0, 0x40, 1, 0, 0).isSupported)
    }

    @Test
    fun unsupportedFamilyIsUnchanged() {
        assertContentEquals(bytes(1, 2, 0x40, 1, 0, 0), patch(1, 2, 0x40, 1, 0, 0).forOop2())
    }

    @Test
    fun wrongLengthIsRejected() {
        assertFailsWith<IllegalArgumentException> { PatchInfo(ByteArray(5)) }
    }

    @Test
    fun inputIsCopied() {
        val src = bytes(0x84, 0x0E, 0x30, 0x01, 0, 0)
        val info = PatchInfo(src)
        src[0] = 0
        assertEquals(0x84, info.bytes()[0].toInt() and 0xFF)
    }
}
