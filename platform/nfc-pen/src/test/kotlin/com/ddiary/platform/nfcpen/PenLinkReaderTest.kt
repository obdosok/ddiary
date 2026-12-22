package com.ddiary.platform.nfcpen

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.Severity
import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.platform.nfcpen.session.PenMessages
import com.ddiary.platform.nfcpen.session.PenMessages.dataReport
import com.ddiary.platform.nfcpen.session.PenMessages.entry
import com.ddiary.platform.nfcpen.wire.hex
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PenLinkReaderTest {
    private val scanTime = 1_800_000_000_000L
    private val records = mutableListOf<LogRecord>()
    private val pauses = mutableListOf<Long>()
    private var idCounter = 0

    private val reader = PenLinkReader(
        clock = object : Clock {
            override fun nowUtcEpochMs() = scanTime

            override fun currentUtcOffsetSeconds() = 0
        },
        offsets = object : LocalOffsetResolver {
            override fun offsetSecondsAt(utcEpochMs: Long) = 3_600
        },
        logger = object : Logger {
            override fun log(record: LogRecord) {
                records += record
            }
        },
        ids = object : IdGenerator {
            override fun nextId() = "trace-${idCounter++}"
        },
        pause = { pauses += it },
    )

    private fun twoSegmentScript(): List<PenTurn> = listOf(
        PenTurn(PenMessages.association()),
        PenTurn(PenMessages.configuration()),
        PenTurn(ByteArray(0)),
        PenTurn(PenMessages.getResponse()),
        PenTurn(PenMessages.segmentInfoResponse(listOf(5 to 2L, 6 to 1L))),
        PenTurn(PenMessages.transferResponse(5)),
        PenTurn(dataReport(1, 1_000, 5, 0, listOf(entry(900, 25), entry(940, 130)))),
        PenTurn(ByteArray(0)),
        PenTurn(PenMessages.transferResponse(6)),
        PenTurn(dataReport(2, 2_000, 6, 0, listOf(entry(1_990, 600)))),
        PenTurn(ByteArray(0)),
        PenTurn(PenMessages.release()),
    )

    private val twoSegmentCode = "nfcpen.read_order.entries_oldest_first.segment_order_oldest_first." +
        "segment_count_2.report_count_2.handshake_ms0.transfer_ms0"

    private fun singleSegment(vararg relatives: Long): List<PenTurn> = listOf(
        PenTurn(PenMessages.association()),
        PenTurn(PenMessages.configuration()),
        PenTurn(ByteArray(0)),
        PenTurn(PenMessages.getResponse()),
        PenTurn(PenMessages.segmentInfoResponse(listOf(5 to relatives.size.toLong()))),
        PenTurn(PenMessages.transferResponse(5)),
        PenTurn(dataReport(1, 1_000, 5, 0, relatives.map { entry(it, 25) })),
        PenTurn(ByteArray(0)),
        PenTurn(PenMessages.release()),
    )

    private fun orderCode(tag: FakeTag): String {
        scanOf(read(tag))
        return records.single().eventCode.value
    }

    private fun read(tag: FakeTag): PenReadResult = reader.read { tag }

    private fun scanOf(result: PenReadResult) = assertIs<PenReadResult.Read>(result).scan

    @Test
    fun readsATwoSegmentSessionEndToEnd() {
        val tag = FakeTag(twoSegmentScript())
        val scan = scanOf(read(tag))
        assertEquals("Novo Nordisk NovoPen 6", scan.model)
        assertEquals("SN123456", scan.serial)
        assertEquals(
            listOf(
                PenDoseReading(900, InsulinUnits(2.5), EventTime(scanTime - 100_000, 3_600)),
                PenDoseReading(940, InsulinUnits(13.0), EventTime(scanTime - 60_000, 3_600)),
                PenDoseReading(1_990, InsulinUnits(60.0), EventTime(scanTime - 10_000, 3_600)),
            ),
            scan.readings,
        )
        assertTrue(tag.connected)
        assertEquals(1, tag.closed)
        assertEquals(listOf(1_000, 3_000), tag.timeouts)
        assertEquals(listOf(twoSegmentCode), records.map { it.eventCode.value })
    }

    @Test
    fun numbersManagerRecordsOneAbovePenAndAcknowledgesEveryPenRecord() {
        val tag = FakeTag(twoSegmentScript())
        read(tag)
        assertEquals(listOf(1, 3, 5, 7, 9, 11, 13, 15, 1, 3, 5), tag.managerSequences)
        assertEquals(12, tag.acknowledgements)
        assertContentEquals(hex("E4 00 00 02 00 00"), tag.managerInners.last())
    }

    @Test
    fun selectsTheTagInTheSpecifiedOrder() {
        val tag = FakeTag(twoSegmentScript())
        read(tag)
        assertContentEquals(hex("00 A4 04 00 07 D2 76 00 00 85 01 01 00"), tag.commands[0])
        assertContentEquals(hex("00 A4 00 0C 02 E1 03"), tag.commands[1])
        assertContentEquals(hex("00 B0 00 00 0F"), tag.commands[2])
        assertContentEquals(hex("00 A4 00 0C 02 E1 04"), tag.commands[3])
        assertContentEquals(hex("00 B0 00 00 02"), tag.commands[4])
    }

    @Test
    fun readsInChunksOfTheMaximumReadSize() {
        val tag = FakeTag(twoSegmentScript(), mle = 20)
        assertEquals(3, scanOf(read(tag)).readings.size)
        val bodyReads = tag.commands.filter { it[1] == 0xB0.toByte() && it[2].toInt() == 0 && it[3].toInt() == 2 }
        assertTrue(bodyReads.isNotEmpty() && bodyReads.all { (it[4].toInt() and 0xFF) <= 20 })
        assertTrue(tag.commands.any { it[1] == 0xB0.toByte() && (it[4].toInt() and 0xFF) == 20 })
    }

    @Test
    fun writesInChunksOfTheMaximumCommandSize() {
        val tag = FakeTag(twoSegmentScript(), mlc = 16)
        assertEquals(3, scanOf(read(tag)).readings.size)
        val updates = tag.commands.filter { it[1] == 0xD6.toByte() }
        assertTrue(updates.all { (it[4].toInt() and 0xFF) <= 16 })
        assertTrue(updates.size > tag.managerInners.size + tag.acknowledgements)
    }

    @Test
    fun lostTagMidSessionIsTagLostAndTheLinkIsClosed() {
        val tag = FakeTag(twoSegmentScript()).apply { loseAfterCommands = 30 }
        assertEquals(PenReadResult.TagLost, read(tag))
        assertEquals(1, tag.closed)
        assertEquals(listOf(PenLinkReader.TAG_LOST), records.map { it.eventCode.value })
    }

    @Test
    fun staleTagMidSessionIsTagLostAndTheLinkIsClosed() {
        val tag = FakeTag(twoSegmentScript()).apply { staleAfterCommands = 30 }
        assertEquals(PenReadResult.TagLost, read(tag))
        assertEquals(1, tag.closed)
        assertEquals(listOf(PenLinkReader.TAG_LOST), records.map { it.eventCode.value })
    }

    @Test
    fun lostTagDuringConnectIsTagLostAndTheLinkIsClosed() {
        val tag = FakeTag(twoSegmentScript()).apply { failConnect = true }
        assertEquals(PenReadResult.TagLost, read(tag))
        assertEquals(1, tag.closed)
    }

    @Test
    fun lostTagDuringSelectionIsTagLost() {
        val tag = FakeTag(twoSegmentScript()).apply { loseAfterCommands = 0 }
        assertEquals(PenReadResult.TagLost, read(tag))
        assertEquals(1, tag.closed)
    }

    @Test
    fun closeIsCalledAndFailureLoggedWhenCloseThrows() {
        val tag = FakeTag(twoSegmentScript()).apply { failClose = true }
        assertIs<PenReadResult.Read>(read(tag))
        assertEquals(1, tag.closed)
        assertEquals(listOf(twoSegmentCode, PenLinkReader.CLOSE_FAILED), records.map { it.eventCode.value })
    }

    @Test
    fun closeIsCalledWhenTheSessionFails() {
        val tag = FakeTag(listOf(PenTurn(PenMessages.abort())))
        assertEquals(PenReadResult.Malformed, read(tag))
        assertEquals(1, tag.closed)
        assertEquals(listOf(PenLinkReader.MALFORMED), records.map { it.eventCode.value })
    }

    @Test
    fun malformedLogsWhereTheSessionRejectedTheMessageWithoutItsContent() {
        val tag = FakeTag(listOf(PenTurn(PenMessages.abort())))
        assertEquals(PenReadResult.Malformed, read(tag))
        val error = records.single().error
        assertNotNull(error)
        assertEquals(Rejection::class.qualifiedName, error.typeName)
        assertTrue(error.stackTrace.contains("PenSession"))
    }

    @Test
    fun aRecordThatBreaksTheFramingLogsWhichRule() {
        val tag = FakeTag(twoSegmentScript()).apply { putRawRecord(hex("D1 03 02 50 48 44 45 00")) }
        read(tag)
        assertTrue(records.any { it.eventCode.value == "nfcpen.malformed_record.invalid_sequence_byte_4" })
    }

    @Test
    fun emptyPenTurnsBeforeTheSegmentDataAndTheReleaseAnswerAreHandedBack() {
        val script = twoSegmentScript().toMutableList()
        script.add(6, PenTurn(ByteArray(0)))
        script.add(6, PenTurn(ByteArray(0)))
        script.add(script.size - 1, PenTurn(ByteArray(0)))
        val scan = scanOf(read(FakeTag(script)))
        assertEquals(3, scan.readings.size)
        assertEquals(listOf(twoSegmentCode), records.map { it.eventCode.value })
    }

    @Test
    fun aPenThatReleasesAfterItsLastSegmentEndsTheReadNormally() {
        val release = listOf(PenTurn(PenMessages.releaseRequest()), PenTurn(PenMessages.release()))
        val script = twoSegmentScript().dropLast(2) + release
        assertEquals(3, scanOf(read(FakeTag(script))).readings.size)
        assertEquals(listOf(twoSegmentCode), records.map { it.eventCode.value })
    }

    @Test
    fun aPenThatReleasesBeforeItsLastSegmentIsMalformedAndLogsWhere() {
        val release = listOf(PenTurn(PenMessages.releaseRequest()), PenTurn(PenMessages.release()))
        val script = twoSegmentScript().take(7) + release
        assertEquals(PenReadResult.Malformed, read(FakeTag(script)))
        assertEquals(listOf("nfcpen.pen_released_in.aftersegment.remaining_1"), records.map { it.eventCode.value })
    }

    @Test
    fun aTagWithoutIsoDepIsNotAPenAndNothingIsClosed() {
        assertEquals(PenReadResult.NotAPen, reader.read { null })
        assertEquals(listOf(PenLinkReader.NOT_A_PEN), records.map { it.eventCode.value })
    }

    @Test
    fun tagWithoutTheNdefApplicationIsNotAPen() {
        val tag = FakeTag(twoSegmentScript()).apply { selectApplicationStatus = 0x6A82 }
        assertEquals(PenReadResult.NotAPen, read(tag))
        assertEquals(1, tag.closed)
    }

    @Test
    fun foreignNdefContentIsNotAPen() {
        val tag = FakeTag(emptyList()).apply { putRawRecord(hex("D1 01 05 55 00 61 62 63 64")) }
        assertEquals(PenReadResult.NotAPen, read(tag))
        val phdLikeButOtherType = FakeTag(emptyList()).apply { putRawRecord(hex("D1 03 01 41 42 43 80")) }
        assertEquals(PenReadResult.NotAPen, read(phdLikeButOtherType))
    }

    @Test
    fun brokenPhdRecordIsMalformed() {
        val tag = FakeTag(emptyList()).apply { putRawRecord(hex("D1 03 05 50 48 44 80")) }
        assertEquals(PenReadResult.Malformed, read(tag))
    }

    @Test
    fun associationWithoutThe20601ElementIsNotAPenEndToEnd() {
        val tag = FakeTag(listOf(PenTurn(PenMessages.association(listOf(0x1234 to ByteArray(4))))))
        assertEquals(PenReadResult.NotAPen, read(tag))
        assertEquals(listOf(PenLinkReader.NOT_A_PEN), records.map { it.eventCode.value })
    }

    @Test
    fun unsupportedConfigurationIsUnsupported() {
        val script = listOf(PenTurn(PenMessages.association()), PenTurn(PenMessages.configuration(unitCode = 1)))
        assertEquals(PenReadResult.Unsupported, read(FakeTag(script)))
        assertEquals(listOf(PenLinkReader.UNSUPPORTED), records.map { it.eventCode.value })
    }

    @Test
    fun emptyTagThatNeverAnswersIsNotAPen() {
        val tag = FakeTag(emptyList())
        assertEquals(PenReadResult.NotAPen, read(tag))
        assertEquals(40, pauses.size)
    }

    @Test
    fun penThatStopsAnsweringMidSessionIsMalformed() {
        val tag = FakeTag(twoSegmentScript().take(2))
        assertEquals(PenReadResult.Malformed, read(tag))
    }

    @Test
    fun slowPenAnswerIsPolledAgain() {
        val script = twoSegmentScript().toMutableList()
        script[0] = PenTurn(PenMessages.association(), silentReads = 3)
        assertIs<PenReadResult.Read>(read(FakeTag(script)))
        assertEquals(listOf(50L, 50L, 50L), pauses)
    }

    @Test
    fun wrongSequenceNibbleIsRetriedThenAccepted() {
        val script = twoSegmentScript().toMutableList()
        script[0] = PenTurn(PenMessages.association(), wrongReads = 2)
        assertIs<PenReadResult.Read>(read(FakeTag(script)))
        assertEquals(listOf(50L, 50L), pauses)
    }

    @Test
    fun wrongSequenceNibbleThreeTimesIsMalformed() {
        val script = twoSegmentScript().toMutableList()
        script[0] = PenTurn(PenMessages.association(), sequence = 5)
        assertEquals(PenReadResult.Malformed, read(FakeTag(script)))
        assertEquals(listOf(50L, 50L), pauses)
    }

    @Test
    fun nlenReadIsRetriedOnAFailureStatusThenSucceeds() {
        val tag = FakeTag(twoSegmentScript()).apply { nlenFailures = 2 }
        assertIs<PenReadResult.Read>(read(tag))
        assertEquals(listOf(50L, 50L), pauses)
    }

    @Test
    fun nlenReadFailingThreeTimesIsMalformed() {
        val tag = FakeTag(twoSegmentScript()).apply { nlenFailures = 3 }
        assertEquals(PenReadResult.Malformed, read(tag))
        assertEquals(listOf(50L, 50L), pauses)
    }

    @Test
    fun logsEventCodesOnlyNeverSerialModelOrDoses() {
        read(FakeTag(twoSegmentScript().take(6) + PenTurn(PenMessages.abort())))
        read(FakeTag(twoSegmentScript()).apply { loseAfterCommands = 40 })
        read(FakeTag(twoSegmentScript()).apply { failClose = true })
        assertEquals(
            listOf(PenLinkReader.MALFORMED, PenLinkReader.TAG_LOST, twoSegmentCode, PenLinkReader.CLOSE_FAILED),
            records.map { it.eventCode.value },
        )
        val text = records.joinToString { it.toString() + it.error?.stackTrace.orEmpty() }
        listOf("SN123456", "NovoPen", "Novo Nordisk", "2.5", "13.0", "60.0", "1990", "900").forEach {
            assertTrue(!text.contains(it), "log leaked $it")
        }
        assertTrue(records.all { it.severity == Severity.WARN })
        assertTrue(records.filter { it.eventCode.value != PenLinkReader.MALFORMED }.all { it.error == null })
        assertTrue(records.all { it.eventCode.value.startsWith("nfcpen.") })
    }

    @Test
    fun aNewestFirstPenIsNamedNewestFirst() {
        assertEquals(
            "nfcpen.read_order.entries_newest_first.segment_order_single.segment_count_1.report_count_1." +
                "handshake_ms0.transfer_ms0",
            orderCode(FakeTag(singleSegment(940, 920, 900))),
        )
        assertEquals(Severity.WARN, records.single().severity)
    }

    @Test
    fun anOldestFirstPenIsNamedOldestFirst() {
        assertTrue(orderCode(FakeTag(singleSegment(900, 920, 940))).contains(".entries_oldest_first."))
    }

    @Test
    fun aPenWithBothDirectionsIsNamedMixed() {
        assertTrue(orderCode(FakeTag(singleSegment(900, 940, 920))).contains(".entries_mixed."))
    }

    @Test
    fun aSingleEntryHasNoOrderYet() {
        assertTrue(orderCode(FakeTag(singleSegment(900))).contains(".entries_unknown."))
    }

    @Test
    fun segmentsThatComeNewestFirstAreNamedSo() {
        val script = twoSegmentScript().toMutableList()
        script[6] = PenTurn(dataReport(1, 2_000, 5, 0, listOf(entry(1_990, 25), entry(1_980, 130))))
        script[9] = PenTurn(dataReport(2, 2_000, 6, 0, listOf(entry(900, 600))))
        val code = orderCode(FakeTag(script))
        assertTrue(code.contains(".entries_newest_first.segment_order_newest_first."), code)
    }

    @Test
    fun theOrderIsMeasuredBeforeInvalidEntriesAreDropped() {
        val script = singleSegment(900, 920, 940).toMutableList()
        script[6] = PenTurn(dataReport(1, 1_000, 5, 0, listOf(entry(940, 25), entry(920, 0), entry(900, 25))))
        val tag = FakeTag(script)
        assertEquals(2, scanOf(read(tag)).readings.size)
        assertTrue(records.single().eventCode.value.contains(".entries_newest_first."))
    }

    @Test
    fun theMeasurementLeavesTheReadingsAndTheLogFreeOfDosesAndSerial() {
        val text = records.also { read(FakeTag(twoSegmentScript())) }.joinToString { it.toString() }
        listOf("SN123456", "Novo", "2.5", "13.0", "60.0", "1990", "900", "940").forEach {
            assertTrue(!text.contains(it), "log leaked $it")
        }
    }
}
