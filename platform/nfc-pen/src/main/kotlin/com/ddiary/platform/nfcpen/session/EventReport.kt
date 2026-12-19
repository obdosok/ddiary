package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.wire.ByteReader

/** Confirmed event report data: handle, event time, event type, len-checked body (spec 0005 5.1). */
internal class EventReport(val handle: Int, val eventTime: Long, val eventType: Int, val body: ByteArray) {
    companion object {
        const val MDC_NOTI_CONFIG = 3356
        const val MDC_NOTI_SEGMENT_DATA = 3361

        fun decode(data: ByteArray): EventReport {
            val reader = ByteReader(data)
            val handle = reader.u16()
            val eventTime = reader.u32()
            val eventType = reader.u16()
            val length = reader.u16()
            reader.requireLengthOfRest(length)
            return EventReport(handle, eventTime, eventType, reader.bytes(length))
        }
    }
}
