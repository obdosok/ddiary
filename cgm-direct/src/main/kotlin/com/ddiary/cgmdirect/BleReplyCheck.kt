package com.ddiary.cgmdirect

import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL

/** The reply checks of ADR 0011 Section 4 for a BLE decode, in order; the first failure decides. */
internal object BleReplyCheck {
    fun verify(
        reply: Oop2BleReply?,
        request: BleDecodeRequest,
        processId: Int,
    ): Verdict<DirectCgmEvent.MinuteReading> =
        when {
            reply == null -> Verdict.Rejected(ReplyRejection.MalformedReply)
            reply.rowId != processId -> Verdict.Rejected(ReplyRejection.WrongRequestId)
            reply.glucose == null || reply.sensorMinute == null -> Verdict.Declined
            !SensorClock.consistent(reply.sensorMinute, request.captureTimeUtcMs, request.previous) ->
                Verdict.Rejected(ReplyRejection.SensorTimeMismatch)
            reply.glucose !in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL ->
                Verdict.Rejected(ReplyRejection.ImplausibleValue)
            else -> Verdict.Accepted(
                DirectCgmEvent.MinuteReading(
                    request.serial,
                    reply.sensorMinute,
                    request.captureTimeUtcMs,
                    reply.glucose,
                ),
            )
        }
}
