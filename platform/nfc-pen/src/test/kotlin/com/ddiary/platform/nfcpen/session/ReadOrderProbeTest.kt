package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.session.PenMessages.entry
import kotlin.test.Test
import kotlin.test.assertEquals

class ReadOrderProbeTest {
    private var now = 10_000L
    private val probe = ReadOrderProbe { now }

    @Test
    fun measuresTheHandshakeUntilTheFirstTransferAndTheTransferUntilTheCode() {
        now += 850
        probe.segmentStarted()
        probe.report(listOf(entry(900, 25), entry(940, 25)))
        now += 6_200
        assertEquals(
            "nfcpen.read_order.entries_oldest_first.segment_order_single.segment_count_1.report_count_1." +
                "handshake_ms850.transfer_ms6200",
            probe.code(),
        )
    }

    @Test
    fun theOrderCarriesAcrossReportsOfOneSegmentButNotAcrossSegments() {
        probe.segmentStarted()
        probe.report(listOf(entry(940, 25)))
        probe.report(listOf(entry(920, 25)))
        probe.segmentStarted()
        probe.report(listOf(entry(1_000, 25)))
        assertEquals(
            "nfcpen.read_order.entries_newest_first.segment_order_oldest_first.segment_count_2.report_count_3." +
                "handshake_ms0.transfer_ms0",
            probe.code(),
        )
    }

    @Test
    fun aReadWithoutSegmentsStillNamesItsHandshake() {
        now += 300
        assertEquals(
            "nfcpen.read_order.entries_unknown.segment_order_none.segment_count_0.report_count_0." +
                "handshake_ms300.transfer_ms0",
            probe.code(),
        )
    }
}
