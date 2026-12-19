package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.unsupported
import com.ddiary.platform.nfcpen.wire.AttributeList
import com.ddiary.platform.nfcpen.wire.ByteReader
import com.ddiary.platform.nfcpen.wire.ByteWriter

/** Configuration report: only the unit code is interpreted, every other attribute is ignored (spec 0005 5.1). */
internal object Configuration {
    private const val ATTR_UNIT_CODE = 2454
    private const val UNIT_CODE_INTERNATIONAL_UNITS = 5472
    private const val ACCEPTED_OK = 0
    private const val REPLY_LENGTH = 4

    /** Returns the config report id; ends the session as unsupported when the unit code is not international units. */
    fun decode(report: EventReport): Int {
        val reader = ByteReader(report.body)
        val reportId = reader.u16()
        val objectCount = reader.u16()
        reader.requireLengthOfRest(reader.u16())
        var unitCode: Int? = null
        repeat(objectCount) {
            reader.u16()
            reader.u16()
            val attributeCount = reader.u16()
            val attributes = reader.bytes(reader.u16())
            val list = AttributeList.parse(attributes, attributeCount) as? AttributeList.Decoded ?: malformed()
            list.attributes.firstOrNull { it.id == ATTR_UNIT_CODE }?.let { unitCode = unitCodeOf(it.value) }
        }
        reader.requireEnd()
        if (unitCode != UNIT_CODE_INTERNATIONAL_UNITS) unsupported()
        return reportId
    }

    private fun unitCodeOf(value: ByteArray): Int? = ByteReader(value).let { reader ->
        reader.readU16()?.takeIf { reader.remaining == 0 }
    }

    fun encodeAccept(reportId: Int): ByteArray = ByteWriter()
        .u16(0)
        .u32(0)
        .u16(EventReport.MDC_NOTI_CONFIG)
        .u16(REPLY_LENGTH)
        .u16(reportId)
        .u16(ACCEPTED_OK)
        .toByteArray()
}
