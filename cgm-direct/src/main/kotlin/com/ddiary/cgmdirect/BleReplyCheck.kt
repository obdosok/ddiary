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
            reply.timestampUtcMs != null && reply.timestampUtcMs != request.captureTimeUtcMs ->
                Verdict.Rejected(ReplyRejection.WrongTimestamp)
            reply.currentMgDl == null -> Verdict.Declined
            else -> dated(reply.currentMgDl, request)
        }

    private fun dated(mgDl: Double, request: BleDecodeRequest): Verdict<DirectCgmEvent.MinuteReading> {
        val minute = SensorClock.minuteAt(request.anchor, request.captureTimeUtcMs)
        return when {
            !SensorClock.consistent(minute, request.captureTimeUtcMs, request.previous) ->
                Verdict.Rejected(ReplyRejection.SensorTimeMismatch)
            mgDl !in MIN_PLAUSIBLE_MG_DL..MAX_PLAUSIBLE_MG_DL -> Verdict.Rejected(ReplyRejection.ImplausibleValue)
            else -> Verdict.Accepted(
                DirectCgmEvent.MinuteReading(request.serial, minute, request.captureTimeUtcMs, mgDl),
            )
        }
    }
}
