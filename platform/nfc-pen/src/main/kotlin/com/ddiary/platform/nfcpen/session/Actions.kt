package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.ByteReader
import com.ddiary.platform.nfcpen.wire.ByteWriter

/** Confirmed action requests to the PM-store and their responses (spec 0005 5.1 "Segment info" and "Transfer"). */
internal object Actions {
    const val MDC_ACT_SEG_GET_INFO = 0x0C0D
    const val MDC_ACT_SEG_TRIG_XFER = 0x0C1C
    const val PM_STORE_HANDLE = 0x0100

    fun encodeRequest(actionType: Int, payload: ByteArray): ByteArray =
        ByteWriter().u16(PM_STORE_HANDLE).u16(actionType).lengthPrefixed(payload).toByteArray()

    /** Returns the response payload; an action type other than [expectedType] is malformed. */
    fun decodeResponse(data: ByteArray, expectedType: Int): ByteArray {
        val reader = ByteReader(data)
        reader.u16()
        if (reader.u16() != expectedType) malformed()
        val length = reader.u16()
        reader.requireLengthOfRest(length)
        return reader.bytes(length)
    }
}
