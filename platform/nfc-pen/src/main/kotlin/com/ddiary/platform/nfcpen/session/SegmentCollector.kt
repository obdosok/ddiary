package com.ddiary.platform.nfcpen.session

import com.ddiary.domain.insulin.PenDoseReading
import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.DataApdu

/** What the manager answers to one segment data report, and whether it finished the segment. */
internal class Received(val acknowledgement: ByteArray, val segmentDone: Boolean)

/** Segment info, transfer triggers and data reports for every segment that holds entries. */
internal class SegmentCollector(
    private val mapper: ReadingMapper,
    private val requester: Requester,
    private val probe: ReadOrderProbe,
) {
    private var pending = ArrayDeque<SegmentInfo>()
    private var current: SegmentInfo? = null
    private var received = 0L
    private val collected = mutableListOf<PenDoseReading>()

    /** Segments with entries not yet triggered. */
    val remaining: Int
        get() = pending.size

    val readings: List<PenDoseReading>
        get() = collected.toList()

    fun requestInfo(): ByteArray = requester.send(DataApdu.CONFIRMED_ACTION, SegmentInfoCodec.encodeRequest())

    fun load(message: PenMessage) {
        val payload = Frames.actionResponse(message, Actions.MDC_ACT_SEG_GET_INFO)
        pending = ArrayDeque(SegmentInfoCodec.decode(payload).filter { it.usageCount > 0 })
    }

    /** Returns the transfer trigger for the next segment, or null when every segment has been read. */
    fun nextTrigger(): ByteArray? {
        val segment = pending.removeFirstOrNull() ?: return null
        current = segment
        probe.segmentStarted()
        received = 0
        return requester.send(DataApdu.CONFIRMED_ACTION, SegmentTransfer.encodeTrigger(segment.instance))
    }

    fun confirmTrigger(message: PenMessage) {
        val segment = current ?: malformed()
        val payload = Frames.actionResponse(message, Actions.MDC_ACT_SEG_TRIG_XFER)
        SegmentTransfer.checkTriggerResponse(payload, segment.instance)
    }

    fun receive(message: PenMessage): Received {
        val segment = current ?: malformed()
        val data = Frames.confirmedEvent(message)
        val report = EventReport.decode(data.payload)
        if (report.eventType != EventReport.MDC_NOTI_SEGMENT_DATA) malformed()
        val segmentData = SegmentTransfer.decodeReport(report)
        if (segmentData.instance != segment.instance || segmentData.firstIndex != received) malformed()
        received += segmentData.count
        if (received > segment.usageCount) malformed()
        probe.report(segmentData.entries)
        segmentData.entries.mapNotNullTo(collected) { mapper.map(report.eventTime, it) }
        val acknowledgement = Frames.replyTo(data, SegmentTransfer.encodeAcknowledgement(segmentData))
        return Received(acknowledgement, received == segment.usageCount)
    }
}
