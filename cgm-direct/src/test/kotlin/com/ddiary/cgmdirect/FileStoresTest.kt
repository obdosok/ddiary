package com.ddiary.cgmdirect

import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FileStoresTest {
    private val dir: File = Files.createTempDirectory("cgm-store").toFile()

    @Test
    fun transportStateRoundTrips() {
        val store = FileSensorTransportStore(dir)
        assertNull(store.load())
        val buffers = listOf(byteArrayOf(9), byteArrayOf(8, 7))
        store.save(testTransport(index = 7, base = 3, buffers = buffers))
        val loaded = FileSensorTransportStore(dir).load()!!
        assertEquals(TAG_SERIAL, loaded.serial)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6), loaded.mac)
        assertEquals(7, loaded.connectionIndex)
        assertEquals(3, loaded.unlockBaseIndex)
        assertEquals(5, loaded.unlockLimit)
        assertContentEquals(TAG_ID, loaded.tagId)
        assertContentEquals(PATCH_BYTES, loaded.patchInfo)
        assertContentEquals(byteArrayOf(8, 7), loaded.loginFor(4))
        assertNull(loaded.loginFor(2))
        assertNull(loaded.loginFor(5))
        assertContentEquals(byteArrayOf(8, 7), loaded.unlockBuffers[1])
    }

    @Test
    fun theAnchorRoundTripsAndAbsenceStaysAbsent() {
        val store = FileSensorTransportStore(dir)
        store.save(testTransport(buffers = emptyList()))
        assertEquals(TEST_ANCHOR, store.load()!!.anchor)
        store.save(testTransport(buffers = emptyList(), anchor = null))
        assertNull(store.load()!!.anchor)
    }

    @Test
    fun savingReplacesTheEarlierState() {
        val store = FileSensorTransportStore(dir)
        store.save(testTransport(index = 1, buffers = emptyList()))
        store.save(testTransport(index = 2, buffers = emptyList()))
        assertEquals(2, store.load()!!.connectionIndex)
        assertEquals(listOf("libre2-transport.bin"), dir.list()!!.toList())
    }

    @Test
    fun clearRemovesTheFile() {
        val store = FileSensorTransportStore(dir)
        store.save(testTransport(index = 1, buffers = emptyList()))
        store.clear()
        assertNull(store.load())
        store.clear()
    }

    @Test
    fun aCorruptFileThrowsInsteadOfReadingAsEmpty() {
        File(dir, "libre2-transport.bin").writeBytes(byteArrayOf(0, 0, 0, 1, 0))
        assertFailsWith<IOException> { FileSensorTransportStore(dir).load() }
        File(dir, "libre2-transport.bin").writeBytes(byteArrayOf(0, 0, 0, 9))
        assertFailsWith<IOException> { FileSensorTransportStore(dir).load() }
    }

    @Test
    fun transportStateNeverPrintsItsContent() {
        val text = testTransport(index = 7, buffers = emptyList()).toString()
        assertEquals("SensorTransport(redacted)", text)
    }

    @Test
    fun pinRoundTrips() {
        val store = FileOop2PinStore(dir)
        assertNull(store.pinned())
        store.pin("aa11")
        assertEquals("aa11", FileOop2PinStore(dir).pinned())
        store.pin("bb22")
        assertEquals("bb22", store.pinned())
    }
}
