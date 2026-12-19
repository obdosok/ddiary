package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.Apdu
import com.ddiary.platform.nfcpen.wire.DataApdu

/** The inner part of one pen record, classified (spec 0005 5.1 "11073-20601 APDU header"). */
internal sealed interface PenMessage {
    data object Empty : PenMessage

    class AssociationRequest(val body: ByteArray) : PenMessage

    data object Abort : PenMessage

    data object ReleaseRequest : PenMessage

    data object ReleaseResponse : PenMessage

    class Data(val invokeId: Int, val choice: Int, val payload: ByteArray) : PenMessage

    companion object {
        fun parse(inner: ByteArray): PenMessage {
            if (inner.isEmpty()) return Empty
            val apdu = Apdu.parse(inner) as? Apdu.Decoded ?: malformed()
            return when (apdu.choice) {
                Apdu.Choice.AARQ -> AssociationRequest(apdu.body)
                Apdu.Choice.ABRT -> Abort
                Apdu.Choice.RLRQ -> ReleaseRequest
                Apdu.Choice.RLRE -> ReleaseResponse
                Apdu.Choice.PRST -> parseData(apdu.body)
                Apdu.Choice.AARE -> malformed()
            }
        }

        private fun parseData(body: ByteArray): PenMessage {
            val data = DataApdu.parse(body) as? DataApdu.Decoded ?: malformed()
            return Data(data.invokeId, data.choice, data.data)
        }

        fun encodeData(invokeId: Int, choice: Int, data: ByteArray): ByteArray =
            Apdu.encode(Apdu.Choice.PRST, DataApdu.encode(invokeId, choice, data))
    }
}
