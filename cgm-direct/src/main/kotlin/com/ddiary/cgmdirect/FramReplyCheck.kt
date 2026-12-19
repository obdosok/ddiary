package com.ddiary.cgmdirect

private const val MILLIS_PER_MINUTE = 60_000L
private const val AGE_SLACK_MINUTES = 5
private const val MAX_AGE_MINUTES = 16 * 24 * 60

/** The reply checks of ADR 0011 Section 4 for a FRAM decode, in order; the first failure decides. */
internal object FramReplyCheck {
    fun verify(reply: Oop2FramReply?, request: FramRequest, processId: Int): Verdict<DecodedFram> = when {
        reply == null -> Verdict.Rejected(ReplyRejection.MalformedReply)
        reply.rowId != processId -> Verdict.Rejected(ReplyRejection.WrongRequestId)
        reply.decodedBuffer == null || reply.decodedBuffer.isEmpty() -> Verdict.Declined
        else -> parsed(reply, reply.decodedBuffer, request)
    }

    private fun parsed(reply: Oop2FramReply, buffer: ByteArray, request: FramRequest): Verdict<DecodedFram> =
        when (val result = FramImage.parse(buffer, request.captureTimeUtcMs)) {
            is FramParseResult.Rejected -> Verdict.Rejected(rejection(result.reason))
            is FramParseResult.Parsed -> matched(reply, result.image, request)
        }

    private fun rejection(reason: FramRejection): ReplyRejection = when (reason) {
        is FramRejection.BadCrc -> ReplyRejection.BadCrc
        is FramRejection.WrongLength, is FramRejection.BadRingIndex -> ReplyRejection.WrongLength
    }

    private fun matched(reply: Oop2FramReply, image: FramImage, request: FramRequest): Verdict<DecodedFram> = when {
        !ageConsistent(image.ageMinutes, request) -> Verdict.Rejected(ReplyRejection.SensorTimeMismatch)
        else -> readings(reply, image, request)
    }

    /** A sensor clock only moves forward, at the pace of real time (within [AGE_SLACK_MINUTES]). */
    private fun ageConsistent(age: Int, request: FramRequest): Boolean {
        val previous = request.previous
        return if (previous == null) {
            age in 0..MAX_AGE_MINUTES
        } else {
            val elapsed = ((request.captureTimeUtcMs - previous.captureTimeUtcMs) / MILLIS_PER_MINUTE)
                .coerceAtLeast(0)
            age >= previous.ageMinutes && age - previous.ageMinutes <= elapsed + AGE_SLACK_MINUTES
        }
    }

    private fun readings(reply: Oop2FramReply, image: FramImage, request: FramRequest): Verdict<DecodedFram> {
        val lifecycle = SensorLifecycle.from(image.state, image.ageMinutes, request.patchInfo.family)
        return if (!lifecycle.emitsReadings) {
            Verdict.Accepted(DecodedFram(image, emptyList()))
        } else {
            when (val built = FramReadings.build(request.serial, image, reply.trendBg, reply.historicBg)) {
                is Verdict.Accepted -> Verdict.Accepted(DecodedFram(image, built.value))
                is Verdict.Rejected -> Verdict.Rejected(built.reason)
                Verdict.Declined -> Verdict.Declined
            }
        }
    }
}
