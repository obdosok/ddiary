package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.DataApdu

/** Shape checks shared by the session steps: which kind of PRST data a step may receive, and the reply frame. */
internal object Frames {
    fun replyTo(request: PenMessage.Data, payload: ByteArray): ByteArray =
        PenMessage.encodeData(request.invokeId, DataApdu.CONFIRMED_EVENT_REPORT_RESPONSE, payload)

    fun confirmedEvent(message: PenMessage): PenMessage.Data {
        val data = message as? PenMessage.Data ?: malformed()
        if (data.choice != DataApdu.CONFIRMED_EVENT_REPORT) malformed()
        return data
    }

    fun actionResponse(message: PenMessage, actionType: Int): ByteArray {
        val data = message as? PenMessage.Data ?: malformed()
        if (data.choice != DataApdu.CONFIRMED_ACTION_RESPONSE) malformed()
        return Actions.decodeResponse(data.payload, actionType)
    }
}
