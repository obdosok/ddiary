package com.ddiary.platform.nfcpen.session

/** Frames the manager's own requests with the invoke id of the last PRST the pen sent (spec 0005 5.1). */
internal class Requester {
    private var lastPenInvokeId = 0

    fun observe(message: PenMessage) {
        if (message is PenMessage.Data) lastPenInvokeId = message.invokeId
    }

    fun send(choice: Int, payload: ByteArray): ByteArray = PenMessage.encodeData(lastPenInvokeId, choice, payload)
}
