package com.ddiary.platform.nfcpen.session

import com.ddiary.platform.nfcpen.malformed
import com.ddiary.platform.nfcpen.wire.DataApdu

/** Association, configuration and device attributes: the part of a session before any dose data. */
internal class Handshake(private val requester: Requester) {
    private var configHandle = 0
    private var attributeRequests = 0
    var model = ""
        private set
    var serial = ""
        private set

    fun associate(message: PenMessage): ByteArray {
        val request = message as? PenMessage.AssociationRequest ?: malformed()
        return Association.encodeResponse(Association.decodeRequest(request.body))
    }

    fun configure(message: PenMessage): ByteArray {
        val data = Frames.confirmedEvent(message)
        val report = EventReport.decode(data.payload)
        if (report.eventType != EventReport.MDC_NOTI_CONFIG) malformed()
        val reportId = Configuration.decode(report)
        configHandle = report.handle
        return Frames.replyTo(data, Configuration.encodeAccept(reportId))
    }

    fun requestAttributes(): ByteArray {
        attributeRequests++
        return requester.send(DataApdu.GET, DeviceAttributesCodec.encodeGet(configHandle))
    }

    /** Returns the next GET to send while model or serial is still missing, or null once both are known. */
    fun readAttributes(message: PenMessage): ByteArray? {
        val data = message as? PenMessage.Data ?: malformed()
        if (data.choice != DataApdu.GET_RESPONSE && data.choice != DataApdu.GET) malformed()
        val attributes = DeviceAttributesCodec.decodeResponse(data.payload)
        model = attributes.model ?: model
        serial = attributes.serial ?: serial
        if (model.isNotEmpty() && serial.isNotEmpty()) return null
        if (attributeRequests >= MAX_ATTRIBUTE_REQUESTS) malformed()
        return requestAttributes()
    }

    private companion object {
        private const val MAX_ATTRIBUTE_REQUESTS = 2
    }
}
