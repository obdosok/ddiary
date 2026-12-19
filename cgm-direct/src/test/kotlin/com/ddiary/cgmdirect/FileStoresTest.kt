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
        store.save(SensorTransport(TAG_SERIAL, byteArrayOf(1, 2, 3, 4, 5, 6), 7, buffers))
        val loaded = FileSensorTransportStore(dir).load()!!
        assertEquals(TAG_SERIAL, loaded.serial)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6), loaded.mac)
        assertEquals(7, loaded.connectionIndex)
        assertContentEquals(byteArrayOf(8, 7), loaded.unlockBuffers[1])
    }

    @Test
    fun savingReplacesTheEarlierState() {
        val store = FileSensorTransportStore(dir)
        store.save(SensorTransport(TAG_SERIAL, ByteArray(6), 1, emptyList()))
        store.save(SensorTransport(TAG_SERIAL, ByteArray(6), 2, emptyList()))
        assertEquals(2, store.load()!!.connectionIndex)
        assertEquals(listOf("libre2-transport.bin"), dir.list()!!.toList())
    }

    @Test
    fun clearRemovesTheFile() {
        val store = FileSensorTransportStore(dir)
        store.save(SensorTransport(TAG_SERIAL, ByteArray(6), 1, emptyList()))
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
        val text = SensorTransport(TAG_SERIAL, byteArrayOf(1, 2, 3, 4, 5, 6), 7, emptyList()).toString()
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
