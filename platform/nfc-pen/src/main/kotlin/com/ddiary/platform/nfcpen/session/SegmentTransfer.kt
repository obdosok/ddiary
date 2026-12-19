package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.PenLimits
import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.ByteReader
import com.ddiary.platform.nfcpen.wire.ByteWriter
import com.ddiary.platform.nfcpen.wire.PenDoseEntry

/** One segment data report: the entries are still raw 12-byte records. */
internal class SegmentData(
    val instance: Int,
    val firstIndex: Long,
    val count: Int,
    val entries: List<ByteArray>,
)

/** Segment transfer trigger and data reports with their acknowledgements (spec 0005 5.1 "Transfer"). */
internal object SegmentTransfer {
    private const val NO_CURRENT_TIME = 0xFFFFFFFFL
    private const val ACK_REPLY_LENGTH = 12
    private const val STATUS_CONFIRMED = 0x0080
    private const val TRANSFER_OK = 0

    fun encodeTrigger(instance: Int): ByteArray =
        Actions.encodeRequest(Actions.MDC_ACT_SEG_TRIG_XFER, ByteWriter().u16(instance).toByteArray())

    fun checkTriggerResponse(payload: ByteArray, instance: Int) {
        val reader = ByteReader(payload)
        if (reader.u16() != instance) malformed()
        if (reader.u16() != TRANSFER_OK) malformed()
        reader.requireEnd()
    }

    fun decodeReport(report: EventReport): SegmentData {
        val reader = ByteReader(report.body)
        val instance = reader.u16()
        val firstIndex = reader.u32()
        val count = reader.u32()
        reader.u16()
        val byteCount = reader.u16()
        if (count > PenLimits.MAX_ENTRIES) malformed()
        if (byteCount != count.toInt() * PenDoseEntry.ENTRY_SIZE) malformed()
        reader.requireLengthOfRest(byteCount)
        val entries = List(count.toInt()) { reader.bytes(PenDoseEntry.ENTRY_SIZE) }
        return SegmentData(instance, firstIndex, count.toInt(), entries)
    }

    fun encodeAcknowledgement(data: SegmentData): ByteArray = ByteWriter()
        .u16(Actions.PM_STORE_HANDLE)
        .u32(NO_CURRENT_TIME)
        .u16(EventReport.MDC_NOTI_SEGMENT_DATA)
        .u16(ACK_REPLY_LENGTH)
        .u16(data.instance)
        .u32(data.firstIndex)
        .u32(data.count.toLong())
        .u16(STATUS_CONFIRMED)
        .toByteArray()
}
