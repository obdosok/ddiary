package com.ddiary.platform.nfcpen

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Logger
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.platform.nfcpen.session.PenSession
import com.ddiary.platform.nfcpen.session.ReadingMapper
import com.ddiary.platform.nfcpen.transport.Pause
import com.ddiary.platform.nfcpen.transport.PenLink
import java.io.IOException

/** One bounded read session over an opened link, free of Android types; logs event codes only (ADR 0008). */
internal class PenLinkReader(
    private val clock: Clock,
    private val offsets: LocalOffsetResolver,
    private val logger: Logger,
    private val ids: IdGenerator,
    private val pause: Pause,
) {
    fun read(knownCounters: Map<String, Long>, open: () -> PenLink?): PenReadResult {
        val link = open() ?: return failed(PenReadResult.NotAPen, null)
        var runner: PenSessionRunner? = null
        val result = try {
            link.connect()
            val scanTime = clock.nowUtcEpochMs()
            val session = PenSession(ReadingMapper(scanTime, offsets.offsetSecondsAt(scanTime)), knownCounters)
            PenSessionRunner(link, pause).also { runner = it }.run(session).also { logRead(it, session, scanTime) }
        } catch (expectedLoss: IOException) {
            PenReadResult.TagLost
        } catch (expectedStaleTag: SecurityException) {
            // Android reports a tag that left the field before the read as "out of date" (ADR 0010).
            PenReadResult.TagLost
        } finally {
            close(link)
        }
        return if (result is PenReadResult.Failure) failed(result, runner?.rejection) else result
    }

    private fun logRead(result: PenReadResult, session: PenSession, startedAt: Long) {
        if (result !is PenReadResult.Read) return
        val ending = if (session.stoppedResult == null) "complete" else "stopped"
        val millis = clock.nowUtcEpochMs() - startedAt
        log(Severity.INFO, "nfcpen.read_$ending.reports_${session.reports}.ms_$millis", null)
    }

    private fun close(link: PenLink) {
        try {
            link.close()
        } catch (expectedCloseFailure: IOException) {
            log(Severity.WARN, CLOSE_FAILED, null)
        }
    }

    private fun failed(result: PenReadResult.Failure, rejection: Rejection?): PenReadResult {
        val code = when (result) {
            PenReadResult.TagLost -> TAG_LOST
            PenReadResult.NotAPen -> NOT_A_PEN
            PenReadResult.Unsupported -> UNSUPPORTED
            PenReadResult.Malformed -> MALFORMED
        }
        log(Severity.WARN, rejection?.code ?: code, rejection)
        return result
    }

    // The redacted stack names the decoder line that rejected the pen; it carries no message bytes (ADR 0008).
    private fun log(severity: Severity, code: String, rejection: Rejection?) {
        logger.log(
            LogRecord(
                traceId = TraceId(ids.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = severity,
                eventCode = LogEventCode(code),
                error = rejection?.let(RedactedError::from),
            ),
        )
    }

    companion object {
        const val TAG_LOST = "nfcpen.tag_lost"
        const val NOT_A_PEN = "nfcpen.not_a_pen"
        const val UNSUPPORTED = "nfcpen.unsupported"
        const val MALFORMED = "nfcpen.malformed"
        const val CLOSE_FAILED = "nfcpen.close_failed"
    }
}
