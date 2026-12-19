package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.PenLimits
import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.unsupported
import com.ddiary.platform.nfcpen.wire.AttributeList
import com.ddiary.platform.nfcpen.wire.ByteReader

/** One PM-store segment: its instance number and the number of entries in it. */
internal class SegmentInfo(val instance: Int, val usageCount: Long)

/** Segment info request and response (spec 0005 5.1 "Segment info"). */
internal object SegmentInfoCodec {
    private const val ATTR_SEGMENT_MAP = 2638
    private const val ATTR_USAGE_COUNT = 2427
    private const val METRIC_TYPE_DOSE = 130
    private const val VALUE_MAP_WITH_ATTRIBUTE = 4
    private const val OBJECT_BOLUS = 13313
    private const val OBJECT_BOLUS_TWO = 13314
    private const val OBJECT_REMAINING = 61440
    private const val ATTR_BOLUS = 2646
    private const val ATTR_OTHER = 2662
    private val ALL_SEGMENTS = byteArrayOf(0x00, 0x01, 0x00, 0x02, 0x00, 0x00)

    /** The only supported layout: (object type, attribute id) per map entry, in this order. */
    private val DOSE_LOG_LAYOUT = listOf(
        OBJECT_BOLUS to ATTR_BOLUS,
        OBJECT_BOLUS_TWO to ATTR_OTHER,
        OBJECT_REMAINING to ATTR_OTHER,
    )

    fun encodeRequest(): ByteArray = Actions.encodeRequest(Actions.MDC_ACT_SEG_GET_INFO, ALL_SEGMENTS)

    fun decode(payload: ByteArray): List<SegmentInfo> {
        val reader = ByteReader(payload)
        val count = reader.u16()
        reader.requireLengthOfRest(reader.u16())
        if (count > PenLimits.MAX_SEGMENTS) malformed()
        val segments = List(count) { decodeSegment(reader) }
        reader.requireEnd()
        if (segments.sumOf { it.usageCount } > PenLimits.MAX_ENTRIES) malformed()
        return segments
    }

    private fun decodeSegment(reader: ByteReader): SegmentInfo {
        val instance = reader.u16()
        val attributeCount = reader.u16()
        val attributes = reader.bytes(reader.u16())
        val list = AttributeList.parse(attributes, attributeCount) as? AttributeList.Decoded ?: malformed()
        val map = list.attributes.firstOrNull { it.id == ATTR_SEGMENT_MAP } ?: malformed()
        val usage = list.attributes.firstOrNull { it.id == ATTR_USAGE_COUNT } ?: malformed()
        checkLayout(map.value)
        return SegmentInfo(instance, ByteReader(usage.value).u32())
    }

    private fun checkLayout(map: ByteArray) {
        val reader = ByteReader(map)
        reader.u16()
        val count = reader.u16()
        reader.requireLengthOfRest(reader.u16())
        if (count != DOSE_LOG_LAYOUT.size) unsupported()
        val layout = List(count) { readMapEntry(reader) }
        reader.requireEnd()
        if (layout != DOSE_LOG_LAYOUT) unsupported()
    }

    private fun readMapEntry(reader: ByteReader): Pair<Int, Int> {
        reader.u16()
        if (reader.u16() != METRIC_TYPE_DOSE) unsupported()
        val objectType = reader.u16()
        reader.u16()
        reader.u16()
        val valueMapLength = reader.u16()
        val valueMap = ByteReader(reader.bytes(valueMapLength))
        if (valueMapLength != VALUE_MAP_WITH_ATTRIBUTE) unsupported()
        val attributeId = valueMap.u16()
        return objectType to attributeId
    }
}
