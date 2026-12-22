package com.ddiary.platform.nfcpen.session

import com.ddiary.domain.EventTime
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.domain.insulin.PenScan
import com.ddiary.platform.nfcpen.PenReadResult
import com.ddiary.platform.nfcpen.session.PenMessages.dataReport
import com.ddiary.platform.nfcpen.session.PenMessages.entry
import com.ddiary.platform.nfcpen.wire.Apdu
import com.ddiary.platform.nfcpen.wire.hex
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PenSessionTest {
    private val scanTime = 1_800_000_000_000L
    private val offset = 7_200

    private fun session() = PenSession(ReadingMapper(scanTime, offset), ReadOrderProbe { 0L })

    private fun PenSession.sent(inner: ByteArray): ByteArray = assertIs<SessionStep.Send>(onTurn(inner)).inner

    private fun PenSession.result(inner: ByteArray): PenReadResult = assertIs<SessionStep.Done>(onTurn(inner)).result

    private fun PenSession.toSegmentInfo(): PenSession = apply {
        sent(PenMessages.association())
        sent(PenMessages.configuration())
        sent(ByteArray(0))
        sent(PenMessages.getResponse())
    }

    private fun PenSession.toTransfer(segments: List<Pair<Int, Long>>): PenSession = apply {
        toSegmentInfo()
        sent(PenMessages.segmentInfoResponse(segments))
    }

    private fun PenSession.toReceiving(segments: List<Pair<Int, Long>>): PenSession = apply {
        toTransfer(segments)
        sent(PenMessages.transferResponse(segments.first().first))
    }

    @Test
    fun answersEachPenTurnWithTheSpecifiedBytes() {
        val session = session()
        val aare = session.sent(PenMessages.association())
        assertContentEquals(
            hex(
                "E3 00 00 2C 00 03 50 79 00 26 00 00 80 00 80 00 00 00 80 00 80 00 00 00 80 00 00 00 " +
                    "00 08 01 02 03 04 05 06 07 08 00 00 00 00 00 00 00 00 00 00",
            ),
            aare,
        )
        val accept = session.sent(PenMessages.configuration(invokeId = 0x0A0B))
        assertContentEquals(
            hex("E7 00 00 16 00 14 0A 0B 02 01 00 0E 00 00 00 00 00 00 0D 1C 00 04 01 02 00 00"),
            accept,
        )
        val get = session.sent(ByteArray(0))
        assertContentEquals(hex("E7 00 00 0E 00 0C 0A 0B 01 03 00 06 00 00 00 00 00 00"), get)
        val info = session.sent(PenMessages.getResponse())
        assertContentEquals(hex("E7 00 00 14 00 12 00 03 01 07 00 0C 01 00 0C 0D 00 06 00 01 00 02 00 00"), info)
        val trigger = session.sent(PenMessages.segmentInfoResponse(listOf(5 to 1L)))
        assertContentEquals(hex("E7 00 00 10 00 0E 00 04 01 07 00 08 01 00 0C 1C 00 02 00 05"), trigger)
        assertContentEquals(ByteArray(0), session.sent(PenMessages.transferResponse(5)))
        val ack = session.sent(dataReport(9, 100, 5, 0, listOf(entry(90, 20))))
        assertContentEquals(
            hex(
                "E7 00 00 1E 00 1C 00 09 02 01 00 16 01 00 FF FF FF FF 0D 21 00 0C " +
                    "00 05 00 00 00 00 00 00 00 01 00 80",
            ),
            ack,
        )
        assertContentEquals(hex("E4 00 00 02 00 00"), session.sent(ByteArray(0)))
    }

    @Test
    fun managerRequestsReuseThePensLastInvokeId() {
        val session = session()
        session.sent(PenMessages.association())
        session.sent(PenMessages.configuration(invokeId = 0x1234))
        val get = session.sent(ByteArray(0))
        assertContentEquals(hex("12 34"), get.copyOfRange(6, 8))
    }

    @Test
    fun readsTwoSegmentsAndMapsInstants() {
        val session = session().toReceiving(listOf(5 to 2L, 6 to 1L))
        session.sent(dataReport(1, 1_000, 5, 0, listOf(entry(900, 25), entry(940, 130))))
        session.sent(ByteArray(0))
        session.sent(PenMessages.transferResponse(6))
        session.sent(dataReport(2, 2_000, 6, 0, listOf(entry(1_990, 600))))
        session.sent(ByteArray(0))
        val done = session.result(PenMessages.release())
        val scan = assertIs<PenReadResult.Read>(done).scan
        assertEquals(
            PenScan(
                "Novo Nordisk NovoPen 6",
                "SN123456",
                listOf(
                    PenDoseReading(900, InsulinUnits(2.5), EventTime(scanTime - 100_000, offset)),
                    PenDoseReading(940, InsulinUnits(13.0), EventTime(scanTime - 60_000, offset)),
                    PenDoseReading(1_990, InsulinUnits(60.0), EventTime(scanTime - 10_000, offset)),
                ),
            ),
            scan,
        )
    }

    @Test
    fun emptyLogReleasesWithoutTransfer() {
        val session = session().toSegmentInfo()
        assertContentEquals(hex("E4 00 00 02 00 00"), session.sent(PenMessages.segmentInfoResponse(listOf(5 to 0L))))
        val scan = assertIs<PenReadResult.Read>(session.result(PenMessages.release())).scan
        assertEquals(emptyList(), scan.readings)
        assertEquals("SN123456", scan.serial)
    }

    @Test
    fun noSegmentsAlsoReleases() {
        val session = session().toSegmentInfo()
        session.sent(PenMessages.segmentInfoResponse(emptyList()))
        assertIs<PenReadResult.Read>(session.result(PenMessages.release()))
    }

    @Test
    fun dropsInvalidEntriesAndKeepsTheRest() {
        val session = session().toReceiving(listOf(5 to 8L))
        val entries = listOf(
            entry(990, 20, flags = 0),
            entry(990, 0xFFFF),
            entry(990, 601),
            entry(990, 0),
            entry(990, 20, upper = 0x1234),
            entry(1_001, 20),
            entry(990, 600),
            entry(990, 1),
        )
        session.sent(dataReport(1, 1_000, 5, 0, entries))
        session.sent(ByteArray(0))
        val scan = assertIs<PenReadResult.Read>(session.result(PenMessages.release())).scan
        assertEquals(listOf(60.0, 0.1), scan.readings.map { it.units.units })
    }

    @Test
    fun dropsEntriesOlderThanTwelveMonths() {
        val session = session().toReceiving(listOf(5 to 3L))
        val year = 365L * 24 * 3_600
        val now = year + 10_000
        session.sent(dataReport(1, now, 5, 0, listOf(entry(9_999, 10), entry(10_000, 20), entry(10_001, 30))))
        session.sent(ByteArray(0))
        val scan = assertIs<PenReadResult.Read>(session.result(PenMessages.release())).scan
        assertEquals(listOf(2.0, 3.0), scan.readings.map { it.units.units })
    }

    @Test
    fun associationWithoutThe20601ElementIsNotAPen() {
        assertEquals(PenReadResult.NotAPen, session().result(PenMessages.association(listOf(0x1234 to ByteArray(4)))))
    }

    @Test
    fun otherSystemIdSizeIsNotAPen() {
        val shortId = PenMessages.association(listOf(0x5079 to PenMessages.information(systemIdSize = 6)))
        val result = session().result(shortId)
        assertEquals(PenReadResult.NotAPen, result)
    }

    @Test
    fun unknownElementsAreSkipped() {
        val elements = listOf(0x1234 to ByteArray(3), 0x5079 to PenMessages.information())
        assertIs<SessionStep.Send>(session().onTurn(PenMessages.association(elements)))
    }

    @Test
    fun truncatedAssociationIsMalformed() {
        val aarq = PenMessages.association()
        val cut = aarq.copyOf(aarq.size - 3)
        assertEquals(PenReadResult.Malformed, session().result(cut))
        val shortInfo = PenMessages.association(listOf(0x5079 to ByteArray(6)))
        assertEquals(PenReadResult.Malformed, session().result(shortInfo))
    }

    @Test
    fun firstTurnThatIsNotAnAssociationIsMalformed() {
        assertEquals(PenReadResult.Malformed, session().result(ByteArray(0)))
        assertEquals(PenReadResult.Malformed, session().result(PenMessages.getResponse()))
    }

    @Test
    fun anotherUnitCodeIsUnsupported() {
        val session = session().apply { sent(PenMessages.association()) }
        assertEquals(PenReadResult.Unsupported, session.result(PenMessages.configuration(unitCode = 5473)))
        val missing = session().apply { sent(PenMessages.association()) }
        assertEquals(PenReadResult.Unsupported, missing.result(PenMessages.configuration(unitCode = null)))
    }

    @Test
    fun configurationOfAnotherEventTypeOrShapeIsMalformed() {
        val wrongType = session().apply { sent(PenMessages.association()) }
        assertEquals(PenReadResult.Malformed, wrongType.result(PenMessages.eventReport(1, 0, 3357, ByteArray(6))))
        val notAnEvent = session().apply { sent(PenMessages.association()) }
        assertEquals(PenReadResult.Malformed, notAnEvent.result(PenMessages.getResponse()))
        val truncated = session().apply { sent(PenMessages.association()) }
        assertEquals(PenReadResult.Malformed, truncated.result(PenMessages.eventReport(1, 0, 3356, hex("01 02 00 01"))))
    }

    @Test
    fun unsupportedSegmentLayoutIsUnsupported() {
        val layouts = listOf(
            PenMessages.segmentMap(layout = listOf(13313 to 2646, 13314 to 2662)),
            PenMessages.segmentMap(layout = listOf(13313 to 2646, 13314 to 2662, 61440 to 2663)),
            PenMessages.segmentMap(layout = listOf(13313 to 2646, 61440 to 2662, 13314 to 2662)),
            PenMessages.segmentMap(metric = 131),
            PenMessages.segmentMap(valueMapLength = 6),
        )
        for (map in layouts) {
            val session = session().toSegmentInfo()
            val response = PenMessages.segmentInfoResponse(listOf(5 to 1L), map)
            assertEquals(PenReadResult.Unsupported, session.result(response))
        }
    }

    @Test
    fun segmentInfoStructureErrorsAreMalformed() {
        val response = PenMessages.segmentInfoResponse(listOf(5 to 1L))
        assertEquals(PenReadResult.Malformed, session().toSegmentInfo().result(response.copyOf(response.size - 2)))
        val otherAction = PenMessages.actionResponse(0x0C1C, ByteArray(4))
        assertEquals(PenReadResult.Malformed, session().toSegmentInfo().result(otherAction))
        val truncatedMap = PenMessages.segmentMap().copyOf(10)
        assertEquals(
            PenReadResult.Malformed,
            session().toSegmentInfo().result(PenMessages.segmentInfoResponse(listOf(5 to 1L), truncatedMap)),
        )
    }

    @Test
    fun moreThanSixteenSegmentsIsMalformed() {
        val sixteen = (1..16).map { it to 1L }
        assertIs<SessionStep.Send>(session().toSegmentInfo().onTurn(PenMessages.segmentInfoResponse(sixteen)))
        val seventeen = (1..17).map { it to 1L }
        val over = PenMessages.segmentInfoResponse(seventeen)
        assertEquals(PenReadResult.Malformed, session().toSegmentInfo().result(over))
    }

    @Test
    fun moreThanAThousandEntriesIsMalformed() {
        val exact = PenMessages.segmentInfoResponse(listOf(5 to 1_000L))
        assertIs<SessionStep.Send>(session().toSegmentInfo().onTurn(exact))
        val over = PenMessages.segmentInfoResponse(listOf(5 to 600L, 6 to 401L))
        assertEquals(PenReadResult.Malformed, session().toSegmentInfo().result(over))
    }

    @Test
    fun turnLimitEndsTheSessionAsMalformed() {
        val session = session().toReceiving(listOf(5 to 5L))
        val idle = dataReport(1, 100, 5, 0, emptyList())
        var turns = 6
        var step = session.onTurn(idle)
        while (step is SessionStep.Send) {
            turns++
            step = session.onTurn(idle)
        }
        assertEquals(PenReadResult.Malformed, (step as SessionStep.Done).result)
        assertEquals(200, turns)
    }

    @Test
    fun exactlyTwoHundredTurnsAreAllowed() {
        val session = session().toReceiving(listOf(5 to 5L))
        val idle = dataReport(1, 100, 5, 0, emptyList())
        repeat(200 - 6) { assertIs<SessionStep.Send>(session.onTurn(idle)) }
        assertEquals(PenReadResult.Malformed, session.result(idle))
    }

    @Test
    fun abortBeforeCompletionIsMalformed() {
        assertEquals(PenReadResult.Malformed, session().result(PenMessages.abort()))
        val mid = session().toReceiving(listOf(5 to 2L))
        assertEquals(PenReadResult.Malformed, mid.result(PenMessages.abort()))
    }

    @Test
    fun abortAfterAllSegmentsAreCompleteStillYieldsTheScan() {
        val session = session().toReceiving(listOf(5 to 1L))
        session.sent(dataReport(1, 100, 5, 0, listOf(entry(90, 20))))
        session.sent(ByteArray(0))
        val scan = assertIs<PenReadResult.Read>(session.result(PenMessages.abort())).scan
        assertEquals(1, scan.readings.size)
    }

    @Test
    fun penReleaseRequestBeforeCompletionIsMalformedAfterOurRelease() {
        val session = session().toReceiving(listOf(5 to 2L))
        assertContentEquals(hex("E4 00 00 02 00 00"), session.sent(PenMessages.releaseRequest()))
        assertEquals(PenReadResult.Malformed, session.result(PenMessages.release()))
    }

    @Test
    fun releasePhaseOnlyAcceptsAReleaseMessage() {
        val session = session().toSegmentInfo()
        session.sent(PenMessages.segmentInfoResponse(emptyList()))
        assertEquals(PenReadResult.Malformed, session.result(PenMessages.getResponse()))
        val both = session().toSegmentInfo()
        both.sent(PenMessages.segmentInfoResponse(emptyList()))
        assertIs<PenReadResult.Read>(both.result(PenMessages.releaseRequest()))
    }

    @Test
    fun missingSerialIsAskedOnceMoreThenMalformed() {
        val session = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
        }
        val again = session.sent(PenMessages.getResponse(serial = null))
        assertContentEquals(hex("E7 00 00 0E 00 0C 00 03 01 03 00 06 00 00 00 00 00 00"), again)
        assertEquals(PenReadResult.Malformed, session.result(PenMessages.getResponse(serial = null)))
    }

    @Test
    fun missingSerialThenPresentContinues() {
        val session = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
            sent(PenMessages.getResponse(serial = null))
        }
        assertContentEquals(
            hex("E7 00 00 14 00 12 00 03 01 07 00 0C 01 00 0C 0D 00 06 00 01 00 02 00 00"),
            session.sent(PenMessages.getResponse()),
        )
    }

    @Test
    fun missingModelCountsLikeAMissingSerialAndBlankSerialIsMissing() {
        val noModel = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
            sent(PenMessages.getResponse(model = false))
        }
        assertEquals(PenReadResult.Malformed, noModel.result(PenMessages.getResponse(model = false)))
        val blank = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
            sent(PenMessages.getResponse(serial = ""))
        }
        assertEquals(PenReadResult.Malformed, blank.result(PenMessages.getResponse(serial = " ")))
    }

    @Test
    fun getResponseWithOverlongTextOrBadStructureIsMalformed() {
        val long = "x".repeat(65)
        val session = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
        }
        assertEquals(PenReadResult.Malformed, session.result(PenMessages.getResponse(serial = long)))
        val other = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
        }
        assertEquals(PenReadResult.Malformed, other.result(PenMessages.configuration()))
    }

    @Test
    fun getRequestEchoIsAcceptedAsAResponse() {
        val session = session().apply {
            sent(PenMessages.association())
            sent(PenMessages.configuration())
            sent(ByteArray(0))
        }
        val payload = (PenMessage.parse(PenMessages.getResponse()) as PenMessage.Data).payload
        val echoed = PenMessage.encodeData(3, 0x0103, payload)
        assertIs<SessionStep.Send>(session.onTurn(echoed))
    }

    @Test
    fun reportsThatDoNotFitTheTransferAreMalformed() {
        val wrongSegment = session().toReceiving(listOf(5 to 2L))
        assertEquals(PenReadResult.Malformed, wrongSegment.result(dataReport(1, 100, 6, 0, listOf(entry(90, 20)))))
        val gap = session().toReceiving(listOf(5 to 2L))
        assertEquals(PenReadResult.Malformed, gap.result(dataReport(1, 100, 5, 1, listOf(entry(90, 20)))))
        val tooMany = session().toReceiving(listOf(5 to 1L))
        assertEquals(
            PenReadResult.Malformed,
            tooMany.result(dataReport(1, 100, 5, 0, listOf(entry(90, 20), entry(91, 20)))),
        )
        val countMismatch = session().toReceiving(listOf(5 to 2L))
        assertEquals(
            PenReadResult.Malformed,
            countMismatch.result(PenMessages.lyingDataReport(5, listOf(entry(90, 20)), declaredCount = 2)),
        )
        val hugeCount = session().toReceiving(listOf(5 to 2L))
        assertEquals(
            PenReadResult.Malformed,
            hugeCount.result(PenMessages.lyingDataReport(5, emptyList(), declaredCount = 1_001)),
        )
        val otherEvent = session().toReceiving(listOf(5 to 2L))
        assertEquals(PenReadResult.Malformed, otherEvent.result(PenMessages.eventReport(1, 0, 3356, ByteArray(6))))
    }

    @Test
    fun partialReportsAreAcknowledgedAndContinued() {
        val session = session().toReceiving(listOf(5 to 3L))
        session.sent(dataReport(1, 100, 5, 0, listOf(entry(90, 20))))
        val ack = session.sent(dataReport(2, 100, 5, 1, listOf(entry(91, 20), entry(92, 30))))
        assertContentEquals(
            hex(
                "E7 00 00 1E 00 1C 00 02 02 01 00 16 01 00 FF FF FF FF 0D 21 00 0C " +
                    "00 05 00 00 00 01 00 00 00 02 00 80",
            ),
            ack,
        )
        session.sent(ByteArray(0))
        assertEquals(3, assertIs<PenReadResult.Read>(session.result(PenMessages.release())).scan.readings.size)
    }

    @Test
    fun transferRefusalOrWrongSegmentIsMalformed() {
        val refused = session().toTransfer(listOf(5 to 1L))
        assertEquals(PenReadResult.Malformed, refused.result(PenMessages.transferResponse(5, code = 1)))
        val wrong = session().toTransfer(listOf(5 to 1L))
        assertEquals(PenReadResult.Malformed, wrong.result(PenMessages.transferResponse(6)))
        val notAction = session().toTransfer(listOf(5 to 1L))
        assertEquals(PenReadResult.Malformed, notAction.result(PenMessages.getResponse()))
        val silent = session().toTransfer(listOf(5 to 1L))
        assertEquals(PenReadResult.Malformed, silent.result(ByteArray(0)))
    }

    @Test
    fun foreignApduChoicesAreMalformed() {
        val aare = Apdu.encode(Apdu.Choice.AARE, ByteArray(2))
        assertEquals(PenReadResult.Malformed, session().result(aare))
        assertEquals(PenReadResult.Malformed, session().result(hex("E9 00 00 00")))
        assertEquals(PenReadResult.Malformed, session().result(hex("E7 00 00 01 00")))
    }
}
