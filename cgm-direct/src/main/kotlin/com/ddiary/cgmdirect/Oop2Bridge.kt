package com.ddiary.cgmdirect

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private const val DEFAULT_TIMEOUT_MS = 12_000L
private const val QUEUE_CAPACITY = 8
private const val CODE_TIMEOUT = "cgm_direct.oop2_timeout"
private const val CODE_BUSY = "cgm_direct.oop2_busy"
private const val CODE_DECLINED = "cgm_direct.oop2_declined"

/**
 * The OOP2 request/reply pairs of spec 0008 item 11 with the trust checks of ADR 0011 Section 4.
 * One request at a time; the receiver exists only while it is pending. Calls block the calling
 * thread for at most [timeoutMs]; an interrupt cleans up and propagates. A reply that fails a check
 * is logged once by its code and ignored, so a genuine reply can still arrive; it never yields glucose.
 */
class Oop2Bridge(
    private val channel: Oop2Channel,
    private val pin: Oop2Pin,
    private val log: CgmLog,
    private val processId: Int,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    private class Pending {
        val replies = ArrayBlockingQueue<String?>(QUEUE_CAPACITY)
    }

    private val pending = AtomicReference<Pending?>(null)

    fun decodeFram(request: FramRequest): Oop2Outcome<DecodedFram> {
        val extras = mapOf(
            Oop2Wire.EXTRA_PATCH_UID to request.tagId,
            Oop2Wire.EXTRA_PATCH_INFO to request.patchInfo.forOop2(),
            Oop2Wire.EXTRA_DATA_BUFFER to request.fram,
            Oop2Wire.EXTRA_TIMESTAMP to request.captureTimeUtcMs,
            Oop2Wire.EXTRA_SERIAL_NUMBER to request.serial.value,
            Oop2Wire.EXTRA_TAG_ID to request.serial.value,
        )
        return call(Oop2Wire.ACTION_DECODE_FRAM, Oop2Wire.ACTION_FRAM_RESULT, extras) { json ->
            FramReplyCheck.verify(Oop2ReplyParser.fram(json), request, processId)
        }
    }

    fun requestCredentials(request: CredentialsRequest): Oop2Outcome<Oop2Credentials> {
        val extras = mapOf(
            Oop2Wire.EXTRA_PATCH_UID to request.tagId,
            Oop2Wire.EXTRA_PATCH_INFO to request.patchInfo.forOop2(),
            Oop2Wire.EXTRA_ENABLE_TIME to Oop2Wire.ENABLE_TIME,
            Oop2Wire.EXTRA_CONNECTION_INDEX to request.connectionIndex,
            Oop2Wire.EXTRA_BUFFER_COUNT to Oop2Wire.BUFFER_COUNT,
        )
        return call(Oop2Wire.ACTION_ENABLE_STREAMING, Oop2Wire.ACTION_STREAMING_RESULT, extras) { json ->
            CredentialsReplyCheck.verify(Oop2ReplyParser.credentials(json), processId)
        }
    }

    /** Decodes one live BLE packet into the minute reading it carries (spec 0008 item 11, T11.34). */
    fun decodeBle(request: BleDecodeRequest, fields: Oop2BleFields): Oop2Outcome<DirectCgmEvent.MinuteReading> {
        val extras = mapOf(
            Oop2Wire.EXTRA_DATA_BUFFER to request.packet,
            Oop2Wire.EXTRA_TIMESTAMP to request.captureTimeUtcMs,
            Oop2Wire.EXTRA_PATCH_UID to request.tagId,
        )
        return call(Oop2Wire.ACTION_DECODE_BLE, Oop2Wire.ACTION_BLE_RESULT, extras) { json ->
            BleReplyCheck.verify(Oop2ReplyParser.ble(json, fields), request, processId)
        }
    }

    private fun <T> call(
        action: String,
        resultAction: String,
        extras: Map<String, Any>,
        verify: (String?) -> Verdict<T>,
    ): Oop2Outcome<T> = when (pin.check()) {
        Oop2Trust.Trusted -> exclusive(action, resultAction, extras, verify)
        Oop2Trust.NotInstalled -> Oop2Outcome.Refused(RefusalReason.Oop2Unavailable)
        Oop2Trust.StorageFailed -> Oop2Outcome.Refused(RefusalReason.StorageFailed)
        is Oop2Trust.SignatureChanged -> Oop2Outcome.Refused(RefusalReason.Oop2SignatureChanged)
    }

    private fun <T> exclusive(
        action: String,
        resultAction: String,
        extras: Map<String, Any>,
        verify: (String?) -> Verdict<T>,
    ): Oop2Outcome<T> {
        val mine = Pending()
        if (!pending.compareAndSet(null, mine)) {
            log.event(CODE_BUSY)
            return Oop2Outcome.Refused(RefusalReason.Busy)
        }
        var listener: AutoCloseable? = null
        try {
            listener = channel.listen(resultAction) { json -> deliver(mine, json) }
            channel.send(action, extras + (Oop2Wire.EXTRA_PROCESS_ID to processId))
            return await(mine, verify)
        } finally {
            pending.set(null)
            listener?.close()
        }
    }

    private fun deliver(target: Pending, json: String?) {
        if (pending.get() === target) {
            target.replies.offer(json ?: NO_JSON)
        } else {
            log.event(ReplyRejection.NoPendingRequest.code)
        }
    }

    private fun <T> await(mine: Pending, verify: (String?) -> Verdict<T>): Oop2Outcome<T> {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        var contentRejected = false
        var outcome: Oop2Outcome<T>? = null
        while (outcome == null) {
            val remaining = deadline - System.nanoTime()
            val json = if (remaining > 0) mine.replies.poll(remaining, TimeUnit.NANOSECONDS) else null
            if (json == null) {
                log.event(CODE_TIMEOUT)
                val reason = if (contentRejected) RefusalReason.CorruptImage else RefusalReason.Timeout
                outcome = Oop2Outcome.Refused(reason)
            } else {
                when (val verdict = verify(if (json === NO_JSON) null else json)) {
                    is Verdict.Accepted -> outcome = Oop2Outcome.Ok(verdict.value)
                    Verdict.Declined -> {
                        log.event(CODE_DECLINED)
                        outcome = Oop2Outcome.Refused(RefusalReason.Oop2Refused)
                    }
                    is Verdict.Rejected -> {
                        log.event(verdict.reason.code)
                        contentRejected = contentRejected || verdict.reason.isContent
                    }
                }
            }
        }
        return outcome
    }

    private companion object {
        /** Queue elements cannot be null, so a broadcast without the extra is queued as this marker. */
        val NO_JSON = String()
    }
}
