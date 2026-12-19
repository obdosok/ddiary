package com.ddiary.platform.nfcpen

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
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
    fun read(open: () -> PenLink?): PenReadResult {
        val link = open() ?: return failed(PenReadResult.NotAPen)
        val result = try {
            link.connect()
            val scanTime = clock.nowUtcEpochMs()
            val session = PenSession(ReadingMapper(scanTime, offsets.offsetSecondsAt(scanTime)))
            PenSessionRunner(link, pause).run(session)
        } catch (expectedLoss: IOException) {
            PenReadResult.TagLost
        } catch (expectedStaleTag: SecurityException) {
            // Android reports a tag that left the field before the read as "out of date" (ADR 0010).
            PenReadResult.TagLost
        } finally {
            close(link)
        }
        return if (result is PenReadResult.Failure) failed(result) else result
    }

    private fun close(link: PenLink) {
        try {
            link.close()
        } catch (expectedCloseFailure: IOException) {
            log(Severity.WARN, CLOSE_FAILED)
        }
    }

    private fun failed(result: PenReadResult.Failure): PenReadResult {
        val code = when (result) {
            PenReadResult.TagLost -> TAG_LOST
            PenReadResult.NotAPen -> NOT_A_PEN
            PenReadResult.Unsupported -> UNSUPPORTED
            PenReadResult.Malformed -> MALFORMED
        }
        log(Severity.WARN, code)
        return result
    }

    private fun log(severity: Severity, code: String) {
        logger.log(
            LogRecord(
                traceId = TraceId(ids.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = severity,
                eventCode = LogEventCode(code),
                error = null,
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
