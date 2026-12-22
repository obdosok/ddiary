package com.ddiary.platform.nfcpen

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.Severity
import com.ddiary.platform.nfcpen.session.PenMessages
import com.ddiary.platform.nfcpen.session.PenMessages.dataReport
import com.ddiary.platform.nfcpen.session.PenMessages.entry
import com.ddiary.platform.nfcpen.wire.hex
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Spec 0005 section 5 "Early stop", on synthetic pens. The pen's clock reads [NOW] in every report. */
class PenEarlyStopTest {
    private val records = mutableListOf<LogRecord>()
    private val pauses = mutableListOf<Long>()

    private val reader = PenLinkReader(
        clock = object : Clock {
            override fun nowUtcEpochMs() = 1_800_000_000_000L

            override fun currentUtcOffsetSeconds() = 0
        },
        offsets = object : LocalOffsetResolver {
            override fun offsetSecondsAt(utcEpochMs: Long) = 0
        },
        logger = object : Logger {
            override fun log(record: LogRecord) {
                records += record
            }
        },
        ids = object : IdGenerator {
            override fun nextId() = "trace"
        },
        pause = { pauses += it },
    )

    private fun handshake(vararg segments: Pair<Int, Long>): List<PenTurn> = listOf(
        PenTurn(PenMessages.association()),
        PenTurn(PenMessages.configuration()),
        PenTurn(ByteArray(0)),
        PenTurn(PenMessages.getResponse()),
        PenTurn(PenMessages.segmentInfoResponse(segments.toList())),
        PenTurn(PenMessages.transferResponse(segments.first().first)),
    )

    private fun entries(vararg relatives: Long): List<ByteArray> = relatives.map { entry(it, 25) }

    /** One segment sent in [reports], followed by [tail] (by default the turns of a whole-memory read). */
    private fun pen(
        vararg reports: List<ByteArray>,
        tail: List<PenTurn> = listOf(PenTurn(ByteArray(0)), PenTurn(PenMessages.release())),
    ): FakeTag {
        var index = 0L
        val data = reports.mapIndexed { number, entries ->
            PenTurn(dataReport(number + 1, NOW, 5, index, entries)).also { index += entries.size }
        }
        return FakeTag(handshake(5 to index) + data + tail)
    }

    private fun newestFirstPen(tail: List<PenTurn>? = null): FakeTag {
        val reports = arrayOf(entries(990, 980), entries(970, 960), entries(950, 940), entries(930, 920))
        return if (tail == null) pen(*reports) else pen(reports[0], reports[1], tail = tail)
    }

    private fun read(tag: FakeTag, known: Long?): PenReadResult =
        reader.read(known?.let { mapOf(PenMessages.SERIAL to it) }.orEmpty()) { tag }

    private fun relatives(result: PenReadResult) =
        assertIs<PenReadResult.Read>(result).scan.readings.map { it.relativeSeconds }

    private fun codes() = records.map { it.eventCode.value }

    private fun assertStopped(tag: FakeTag, known: Long, reports: Int, expected: List<Long>) {
        records.clear()
        assertEquals(expected, relatives(read(tag, known)))
        assertContentEquals(RELEASE, tag.managerInners.last())
        assertEquals(listOf("nfcpen.read_stopped.reports_$reports.ms_0"), codes())
        assertEquals(Severity.INFO, records.single().severity)
    }

    private fun assertWholeMemory(tag: FakeTag, known: Long?, expected: List<Long>, reports: Int) {
        records.clear()
        assertEquals(expected, relatives(read(tag, known)))
        assertEquals(listOf("nfcpen.read_complete.reports_$reports.ms_0"), codes())
        assertEquals(Severity.INFO, records.single().severity)
    }

    @Test
    fun newDosesAboveAKnownOneStopTheReadAfterThatReportAndNoneIsMissing() {
        val tag = newestFirstPen()
        assertStopped(tag, 960, 2, listOf(990, 980, 970, 960))
        // The release takes the place of the acknowledgement of the second report.
        assertEquals(8, tag.managerInners.size)
    }

    @Test
    fun withNoNewDoseTheFirstReportEndsTheRead() {
        assertStopped(newestFirstPen(), 990, 1, listOf(990, 980))
    }

    @Test
    fun aKnownCounterInTheMiddleOrAtTheEndOfAReportStopsAfterThatReport() {
        assertStopped(pen(entries(990, 980, 970), entries(960, 950)), 980, 1, listOf(990, 980, 970))
        assertStopped(pen(entries(990, 980, 970), entries(960, 950)), 970, 1, listOf(990, 980, 970))
        assertStopped(pen(entries(990, 980), entries(970, 960)), 975, 2, listOf(990, 980, 970, 960))
    }

    @Test
    fun aSerialWithoutAKnownCounterReadsTheWholeMemory() {
        val all = listOf<Long>(990, 980, 970, 960, 950, 940, 930, 920)
        assertWholeMemory(newestFirstPen(), null, all, 4)
        records.clear()
        val otherPens = mapOf("SN1234567" to 990L, "SN12345" to 990L)
        assertEquals(all, relatives(reader.read(otherPens) { newestFirstPen() }))
    }

    @Test
    fun aCounterAheadOfThePensClockReadsTheWholeMemory() {
        val all = listOf<Long>(990, 980, 970, 960, 950, 940, 930, 920)
        assertWholeMemory(newestFirstPen(), NOW + 1, all, 4)
    }

    @Test
    fun aCounterEqualToThePensClockStillStops() {
        assertStopped(newestFirstPen(), NOW, 1, listOf(990, 980))
    }

    @Test
    fun aPenWithTwoSegmentsWithEntriesIsReadWhole() {
        val script = handshake(5 to 2L, 6 to 2L) + listOf(
            PenTurn(dataReport(1, NOW, 5, 0, entries(990, 980))),
            PenTurn(ByteArray(0)),
            PenTurn(PenMessages.transferResponse(6)),
            PenTurn(dataReport(2, NOW, 6, 0, entries(970, 960))),
            PenTurn(ByteArray(0)),
            PenTurn(PenMessages.release()),
        )
        assertWholeMemory(FakeTag(script), 990, listOf(990, 980, 970, 960), 2)
    }

    @Test
    fun anOldestFirstPenIsReadWhole() {
        assertWholeMemory(pen(entries(900, 920), entries(940, 960)), 920, listOf(900, 920, 940, 960), 2)
        // One entry shows no order, so it must not end the read by itself.
        assertWholeMemory(pen(entries(900), entries(940), entries(960)), 920, listOf(900, 940, 960), 3)
    }

    @Test
    fun aPenWithMixedOrderIsReadWhole() {
        assertWholeMemory(pen(entries(990, 970, 980), entries(960)), 990, listOf(990, 970, 980, 960), 2)
        assertWholeMemory(pen(entries(900, 890), entries(995), entries(700)), 800, listOf(900, 890, 995, 700), 3)
    }

    @Test
    fun singleEntryReportsStopOnceTheyHaveShownTheirOrder() {
        assertStopped(pen(entries(950), entries(900), entries(850)), 950, 2, listOf(950, 900))
    }

    @Test
    fun anInvalidEntryAtTheBoundaryDoesNotStopTheRead() {
        val invalid = entry(960, 25, flags = 0)
        val tag = pen(entries(990, 980) + invalid, entries(950, 940), entries(930))
        assertStopped(tag, 960, 2, listOf(990, 980, 950, 940))
    }

    @Test
    fun aTagLostBeforeTheStopFailsTheRead() {
        // Seven manager records: the last one acknowledges the first report.
        val tag = newestFirstPen().apply { loseWhen = { managerInners.size >= 7 } }
        assertEquals(PenReadResult.TagLost, read(tag, 960))
        assertEquals(listOf(PenLinkReader.TAG_LOST), codes())
    }

    @Test
    fun anErrorBeforeTheStopFailsTheRead() {
        val tag = pen(entries(990, 980), tail = listOf(PenTurn(PenMessages.abort())))
        assertEquals(PenReadResult.Malformed, read(tag, 900))
    }

    @Test
    fun aTagLostWhileTheReleaseIsWrittenStillGivesTheResult() {
        val tag = newestFirstPen().apply { loseWhen = { command -> command.containsSequence(RELEASE) } }
        assertEquals(listOf<Long>(990, 980, 970, 960), relatives(read(tag, 960)))
        assertEquals(listOf("nfcpen.read_stopped.reports_2.ms_0"), codes())
    }

    @Test
    fun aTagLostAfterTheReleaseStillGivesTheResult() {
        val lost = newestFirstPen().apply { loseWhen = { released() } }
        assertStopped(lost, 960, 2, listOf(990, 980, 970, 960))
        val stale = newestFirstPen().apply { staleWhen = { released() } }
        assertStopped(stale, 960, 2, listOf(990, 980, 970, 960))
    }

    @Test
    fun whateverThePenAnswersToTheEarlyReleaseTheResultStands() {
        val answers = listOf(
            PenTurn(PenMessages.release()),
            PenTurn(PenMessages.releaseRequest()),
            PenTurn(dataReport(3, NOW, 5, 4, entries(950, 940))),
            PenTurn(ByteArray(0)),
            PenTurn(PenMessages.abort()),
            PenTurn(hex("FF FF 00 00")),
            PenTurn(PenMessages.release(), sequence = 5),
        )
        answers.forEach { answer ->
            val tag = newestFirstPen(tail = listOf(answer, PenTurn(ByteArray(0)), PenTurn(ByteArray(0))))
            assertStopped(tag, 960, 2, listOf(990, 980, 970, 960))
        }
    }

    @Test
    fun aSilentPenIsNotPolledForLongAfterTheStop() {
        val tag = newestFirstPen(tail = emptyList())
        assertStopped(tag, 960, 2, listOf(990, 980, 970, 960))
        assertTrue(pauses.size <= 5, "polled ${pauses.size} times")
    }

    @Test
    fun aBrokenRecordAfterTheStopStillGivesTheResult() {
        val tag = newestFirstPen(tail = emptyList()).apply {
            loseWhen = {
                if (released()) putRawRecord(hex("D1 03 05 50 48 44 80"))
                false
            }
        }
        assertStopped(tag, 960, 2, listOf(990, 980, 970, 960))
    }

    @Test
    fun theReadLogNamesNoDoseNoDoseTimeAndNoSerial() {
        read(newestFirstPen(), 960)
        read(newestFirstPen(), null)
        val text = records.joinToString { it.toString() }
        listOf(PenMessages.SERIAL, "Novo", "2.5", "990", "960", "920").forEach {
            assertTrue(!text.contains(it), "log leaked $it")
        }
    }

    private fun FakeTag.released() = managerInners.lastOrNull()?.contentEquals(RELEASE) == true

    private fun ByteArray.containsSequence(part: ByteArray) =
        (0..size - part.size).any { copyOfRange(it, it + part.size).contentEquals(part) }

    private companion object {
        const val NOW = 1_000L
        val RELEASE = hex("E4 00 00 02 00 00")
    }
}
