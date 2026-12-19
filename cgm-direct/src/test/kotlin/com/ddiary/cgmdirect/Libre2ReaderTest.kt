package com.ddiary.cgmdirect

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Libre2ReaderTest {
    private val logger = RecordingLogger()
    private val channel = FakeChannel()
    private val store = FakeTransportStore()
    private val clock = FixedClock()
    private val log = CgmLog(logger, clock, SeqIds())
    private val reader = Libre2Reader(
        Oop2Bridge(channel, Oop2Pin(FakeSignature(), FakePinStore(), log), log, PID, timeoutMs = 120),
        store,
        clock,
        log,
    )

    private fun oop2Replies(json: String) {
        channel.onSend = { _, deliver -> deliver(json) }
    }

    private fun scan(tag: FakeTag = FakeTag()) = reader.read(tag)

    @Test
    fun canReadIsTrueOnlyForNfcV() {
        assertTrue(reader.canRead(arrayOf("android.nfc.tech.NfcV", "android.nfc.tech.NdefFormatable")))
        assertEquals(false, reader.canRead(arrayOf("android.nfc.tech.IsoDep", "android.nfc.tech.NfcA")))
    }

    @Test
    fun anActiveSensorGivesAScanAndABackfill() {
        oop2Replies(framReplyJson(syntheticImage()))
        val events = scan()
        val scanned = assertIs<DirectCgmEvent.SensorScanned>(events[0])
        assertEquals(TAG_SERIAL, scanned.serial)
        assertEquals(SensorFamily.Libre2, scanned.family)
        assertEquals(SensorState.Active, scanned.state)
        assertEquals(600, scanned.sensorAgeMinutes)
        assertEquals(CAPTURE_MS, scanned.captureTimeUtcMs)
        val backfill = assertIs<DirectCgmEvent.Backfill>(events[1])
        assertEquals(TAG_SERIAL, backfill.serial)
        assertTrue(backfill.readings.isNotEmpty())
        assertEquals(2, events.size)
        assertEquals(emptyList(), logger.codes)
    }

    @Test
    fun theFramIsReadInThreeBlockChunksAndHandedToOop2() {
        oop2Replies(framReplyJson(syntheticImage()))
        val tag = FakeTag(fram = ByteArray(344) { (it % 251).toByte() })
        scan(tag)
        val reads = tag.commands.filter { it[1] == 0x23.toByte() }
        assertEquals(15, reads.size)
        assertContentEquals(byteArrayOf(0x02, 0x23, 42, 0), reads.last())
        val sentFram = channel.sent.single().second[Oop2Wire.EXTRA_DATA_BUFFER] as ByteArray
        assertContentEquals(ByteArray(344) { (it % 251).toByte() }, sentFram)
    }

    @Test
    fun aWarmUpSensorGivesOnlyTheScan() {
        oop2Replies(framReplyJson(syntheticImage(state = 0x02, age = 20)))
        val events = scan()
        assertEquals(1, events.size)
        assertEquals(SensorState.WarmUp, assertIs<DirectCgmEvent.SensorScanned>(events[0]).state)
    }

    @Test
    fun aNotStartedSensorIsRefused() {
        oop2Replies(framReplyJson(syntheticImage(state = 0x01, age = 0)))
        val events = scan()
        assertIs<DirectCgmEvent.SensorScanned>(events[0])
        assertEquals(DirectCgmEvent.Refused(RefusalReason.NotStarted), events[1])
    }

    @Test
    fun aFailedSensorIsRefused() {
        oop2Replies(framReplyJson(syntheticImage(state = 0x06, age = 900)))
        assertEquals(DirectCgmEvent.Refused(RefusalReason.SensorFailed), scan()[1])
    }

    @Test
    fun anExpiredSensorGivesOnlyTheScan() {
        oop2Replies(framReplyJson(syntheticImage(state = 0x04, age = 20_000)))
        assertEquals(1, scan().size)
    }

    @Test
    fun anUnsupportedFamilyIsRefusedWithoutReadingTheFramOrCallingOop2() {
        val tag = FakeTag(patchInfo = byteArrayOf(0, 0, 0x40, 0x01, 0, 0))
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.UnsupportedSensor)), scan(tag))
        assertEquals(1, tag.commands.size)
        assertEquals(emptyList(), channel.sent)
    }

    @Test
    fun aTagThatFailsMidReadIsRefusedAndLoggedOnce() {
        val tag = FakeTag().apply { failOn = { it[1] == 0x23.toByte() && it[2].toInt() == 6 } }
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.TagReadFailed)), scan(tag))
        assertEquals(listOf("cgm_direct.tag_read_failed"), logger.codes)
        assertEquals(emptyList(), channel.sent)
    }

    @Test
    fun aBadPatchInfoReplyOrABadBlockReplyIsRefusedAndLoggedOnce() {
        val shortPatch = object : TagTransceiver {
            override val tagId = TAG_ID
            override fun transceive(command: ByteArray) = byteArrayOf(0, 1)
        }
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.TagReadFailed)), reader.read(shortPatch))
        assertEquals(listOf("cgm_direct.tag_read_failed"), logger.codes)

        logger.records.clear()
        val badBlocks = object : TagTransceiver {
            private val inner = FakeTag()
            override val tagId = TAG_ID
            override fun transceive(command: ByteArray) =
                if (command[1] == 0x23.toByte()) byteArrayOf(1) else inner.transceive(command)
        }
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.TagReadFailed)), reader.read(badBlocks))
        assertEquals(listOf("cgm_direct.tag_read_failed"), logger.codes)
    }

    @Test
    fun aTagIdOfTheWrongSizeIsRefused() {
        assertEquals(
            listOf(DirectCgmEvent.Refused(RefusalReason.TagReadFailed)),
            scan(FakeTag(tagId = ByteArray(4))),
        )
    }

    @Test
    fun oop2RefusingOrTimingOutIsReportedWithItsReason() {
        oop2Replies("""{"ROW_ID":$PID}""")
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.Oop2Refused)), scan())
        channel.onSend = { _, _ -> }
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.Timeout)), scan())
    }

    @Test
    fun aSecondScanWhoseSensorAgeRunsBackwardsIsNotAccepted() {
        oop2Replies(framReplyJson(syntheticImage(age = 600)))
        assertEquals(2, scan().size)
        clock.nowMs += 60_000L
        oop2Replies(framReplyJson(syntheticImage(age = 500)))
        assertEquals(listOf(DirectCgmEvent.Refused(RefusalReason.CorruptImage)), scan())
        assertTrue("cgm_direct.reply_sensor_time" in logger.codes)
    }

    @Test
    fun aSecondScanAtRealTimePaceIsAccepted() {
        oop2Replies(framReplyJson(syntheticImage(age = 600)))
        scan()
        clock.nowMs += 5 * 60_000L
        oop2Replies(framReplyJson(syntheticImage(age = 605)))
        assertEquals(2, scan().size)
    }

    @Test
    fun enableStreamingStoresTheMacIndexAndUnlockBuffers() {
        oop2Replies(credentialsJson())
        val tag = FakeTag()
        assertNull(reader.enableStreaming(tag))
        val command = tag.commands.last()
        assertContentEquals(byteArrayOf(0x02, 0xA1.toByte(), 0x07, 1, 2), command)
        val stored = store.stored!!
        assertEquals(TAG_SERIAL, stored.serial)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6), stored.mac)
        assertEquals(1, stored.connectionIndex)
        assertEquals(1, stored.unlockBaseIndex)
        assertContentEquals(TAG_ID, stored.tagId)
        assertContentEquals(PATCH_BYTES, stored.patchInfo)
        assertEquals(2, stored.unlockBuffers.size)
        assertEquals(emptyList(), logger.codes)
    }

    @Test
    fun enableStreamingRestartsTheIndexAtOneEvenForTheSameSensor() {
        store.stored = testTransport(index = 4, buffers = emptyList())
        oop2Replies(credentialsJson())
        assertNull(reader.enableStreaming(FakeTag()))
        assertEquals(1, channel.sent.single().second[Oop2Wire.EXTRA_CONNECTION_INDEX])
        assertEquals(1, store.stored!!.connectionIndex)
    }

    @Test
    fun enableStreamingStoresTheAnchorOfTheLastAcceptedScan() {
        oop2Replies(framReplyJson(syntheticImage()))
        reader.read(FakeTag())
        oop2Replies(credentialsJson())
        assertNull(reader.enableStreaming(FakeTag()))
        val anchor = store.stored!!.anchor!!
        assertEquals(CAPTURE_MS, anchor.captureTimeUtcMs)
        assertEquals(600, anchor.ageMinutes)
    }

    @Test
    fun enableStreamingWithoutAScanKeepsTheStoredAnchorOfTheSameSensor() {
        store.stored = testTransport(index = 4, buffers = emptyList())
        oop2Replies(credentialsJson())
        assertNull(reader.enableStreaming(FakeTag()))
        assertEquals(TEST_ANCHOR, store.stored!!.anchor)
    }

    @Test
    fun enableStreamingStartsAtIndexOneForAnotherSensor() {
        store.stored = SensorTransport(
            SensorSerial("0OTHER"), TAG_ID, PATCH_BYTES, ByteArray(6), 4, UnlockWindow(0, emptyList()),
        )
        oop2Replies(credentialsJson())
        assertNull(reader.enableStreaming(FakeTag()))
        assertEquals(1, channel.sent.single().second[Oop2Wire.EXTRA_CONNECTION_INDEX])
    }

    @Test
    fun enableStreamingSurfacesAStoreFailureOnce() {
        oop2Replies(credentialsJson())
        store.failSave = true
        assertEquals(RefusalReason.StorageFailed, reader.enableStreaming(FakeTag()))
        assertEquals(listOf("cgm_direct.transport_store_failed"), logger.codes)

        logger.records.clear()
        store.failSave = false
        store.failLoad = true
        assertEquals(RefusalReason.StorageFailed, reader.enableStreaming(FakeTag()))
        assertEquals(listOf("cgm_direct.transport_store_failed"), logger.codes)
    }

    @Test
    fun enableStreamingReportsATagThatRefusesTheUnlock() {
        oop2Replies(credentialsJson())
        assertEquals(RefusalReason.TagReadFailed, reader.enableStreaming(FakeTag(macReply = byteArrayOf(1))))
        assertNull(store.stored)
        assertEquals(listOf("cgm_direct.tag_read_failed"), logger.codes)
    }

    @Test
    fun enableStreamingReportsATagFailureOnce() {
        val tag = FakeTag().apply { failOn = { it.size > 3 } }
        oop2Replies(credentialsJson())
        assertEquals(RefusalReason.TagReadFailed, reader.enableStreaming(tag))
        assertEquals(listOf("cgm_direct.tag_read_failed"), logger.codes)
    }

    @Test
    fun enableStreamingRefusesUnsupportedFamiliesAndOop2Failures() {
        val unsupported = FakeTag(patchInfo = byteArrayOf(0, 0, 0x40, 0x01, 0, 0))
        assertEquals(RefusalReason.UnsupportedSensor, reader.enableStreaming(unsupported))
        channel.onSend = { _, _ -> }
        assertEquals(RefusalReason.Timeout, reader.enableStreaming(FakeTag()))
        assertNull(store.stored)
    }
}
