package com.ddiary.platform.nfcpen.session

/** Numbers the manager's own requests; replies reuse the pen's invoke id instead (spec 0005 5.1). */
internal class Requester {
    private var nextInvokeId = 1

    fun send(choice: Int, payload: ByteArray): ByteArray = PenMessage.encodeData(nextInvokeId++, choice, payload)
}
