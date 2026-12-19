package com.ddiary.cgmdirect

/** The reply checks for streaming credentials: pending-request and pid echo come first, then non-empty payloads. */
internal object CredentialsReplyCheck {
    fun verify(reply: Oop2CredentialsReply?, processId: Int): Verdict<Oop2Credentials> = when {
        reply == null -> Verdict.Rejected(ReplyRejection.MalformedReply)
        reply.rowId != processId -> Verdict.Rejected(ReplyRejection.WrongRequestId)
        reply.nfcUnlockBuffer == null || reply.nfcUnlockBuffer.isEmpty() -> Verdict.Declined
        reply.btUnlockBuffer == null || reply.btUnlockBuffer.isEmpty() -> Verdict.Declined
        reply.btUnlockBufferArray.orEmpty().any { it.isEmpty() } -> Verdict.Declined
        else -> Verdict.Accepted(
            Oop2Credentials(
                reply.nfcUnlockBuffer,
                listOf(reply.btUnlockBuffer) + reply.btUnlockBufferArray.orEmpty(),
            ),
        )
    }
}
