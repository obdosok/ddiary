package com.ddiary.cgmdirect

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runInterruptible

private const val CODE_DECODE_REFUSED = "cgm_direct.ble_decode_refused"
private const val CODE_NO_ANCHOR = "cgm_direct.stream_no_anchor"

/**
 * Decodes delivered packets one at a time, in order, off the worker loop: the OOP2 call blocks for
 * up to 12 s. Each accepted packet becomes one [DirectCgmEvent.MinuteReading]; a refusal is reported
 * once until the next success. Without an anchor scan the packets cannot be dated (spec 0008 item 11):
 * none is sent to OOP2 and a code is logged once.
 */
internal class PacketDecoder(
    private val parts: StreamParts,
    private val identity: SensorTransport,
    private val log: CgmLog,
    private val dispatcher: CoroutineDispatcher,
) {
    private class Packet(val bytes: ByteArray, val capturedAtMs: Long)

    private val packets = Channel<Packet>(Channel.UNLIMITED)
    private var previous: LastScan? = null
    private var lastRefusal: RefusalReason? = null
    private var anchorLogged = false

    fun offer(packet: ByteArray, capturedAtMs: Long) {
        packets.trySend(Packet(packet, capturedAtMs))
    }

    suspend fun run() {
        for (packet in packets) decode(packet)
    }

    private suspend fun decode(packet: Packet) {
        val anchor = identity.anchor
        if (anchor == null) {
            if (!anchorLogged) log.event(CODE_NO_ANCHOR)
            anchorLogged = true
            return
        }
        val request = BleDecodeRequest(
            identity.serial, identity.tagId, packet.bytes, packet.capturedAtMs, anchor, previous,
        )
        when (val outcome = runInterruptible(dispatcher) { parts.bridge.decodeBle(request) }) {
            is Oop2Outcome.Ok -> {
                previous = LastScan(outcome.value.sensorMinute, packet.capturedAtMs)
                lastRefusal = null
                parts.sink.accept(outcome.value)
            }
            is Oop2Outcome.Refused -> refused(outcome.reason)
        }
    }

    private fun refused(reason: RefusalReason) {
        if (reason == lastRefusal) return
        lastRefusal = reason
        log.event(CODE_DECODE_REFUSED)
        parts.sink.accept(DirectCgmEvent.Refused(reason))
    }
}
