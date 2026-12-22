package com.ddiary.platform.nfcpen

import com.ddiary.platform.nfcpen.session.PenSession
import com.ddiary.platform.nfcpen.session.SessionStep
import com.ddiary.platform.nfcpen.transport.Pause
import com.ddiary.platform.nfcpen.transport.PenLink
import com.ddiary.platform.nfcpen.transport.Type4Channel
import com.ddiary.platform.nfcpen.wire.PhdRecord
import java.io.IOException

/**
 * Drives [PenSession] over a Type 4 tag: reads each pen record, checks its sequence nibble, writes the
 * acknowledgement and the manager's record (spec 0005 5.1 "Link sequence and acknowledgement").
 * Throws `IOException` when the tag is lost, unless the session already stopped at a known dose.
 */
internal class PenSessionRunner(private val link: PenLink, private val pause: Pause) {
    private val channel = Type4Channel(link, pause)
    private var expected = 0
    private var failedReads = 0
    private var emptyPolls = 0
    private var answered = false
    private var stoppedPolls = 0

    /** Where the read was rejected, for the redacted failure log. */
    var rejection: Rejection? = null
        private set

    fun run(session: PenSession): PenReadResult = try {
        link.setTimeoutMs(SELECT_TIMEOUT_MS)
        channel.open()
        link.setTimeoutMs(TURN_TIMEOUT_MS)
        runTurns(session)
    } catch (rejected: Rejection) {
        session.stoppedResult ?: rejected.result.also { rejection = rejected }
    } catch (expectedLoss: IOException) {
        session.stoppedResult ?: throw expectedLoss
    } catch (expectedStaleTag: SecurityException) {
        session.stoppedResult ?: throw expectedStaleTag
    }

    private fun runTurns(session: PenSession): PenReadResult {
        var result: PenReadResult? = null
        while (result == null) result = turn(session)
        return result
    }

    /** One pen turn; null when the loop has to go on, a result when the session ended. */
    private fun turn(session: PenSession): PenReadResult? {
        val record = nextRecord() ?: return pollAgain(session)
        channel.writeMessage(PhdRecord.acknowledgement())
        return when (val step = session.onTurn(record.inner)) {
            is SessionStep.Done -> step.result.also { rejection = session.rejection }
            is SessionStep.Send -> answer(step.inner)
        }
    }

    private fun answer(inner: ByteArray): PenReadResult? {
        channel.writeMessage(PhdRecord.encode((expected + 1) % SEQUENCE_MODULUS, inner))
        expected = (expected + 2) % SEQUENCE_MODULUS
        answered = true
        return null
    }

    private fun pollAgain(session: PenSession): PenReadResult? {
        session.stoppedResult?.let { if (++stoppedPolls > MAX_STOPPED_POLLS) return it }
        pause.pause(POLL_PAUSE_MS)
        return null
    }

    /** The pen's record when it is there with the expected nibble; null when the read has to be repeated. */
    private fun nextRecord(): PhdRecord.Decoded? {
        val raw = channel.readMessage()
        emptyPolls = if (raw == null) emptyPolls + 1 else 0
        if (emptyPolls > MAX_EMPTY_POLLS) throw Rejection(unanswered())
        val record = raw?.let(PhdRecord::parse)
        if (record is PhdRecord.Malformed) throw rejection(record)
        val decoded = record as? PhdRecord.Decoded
        if (decoded != null && decoded.sequence != expected) failedReads++
        if (failedReads >= MAX_FAILED_READS) malformed()
        return decoded?.takeIf { it.sequence == expected }
    }

    private fun rejection(record: PhdRecord.Malformed): Rejection {
        val result = rejectedRecord(record)
        return Rejection(result, if (result == PenReadResult.Malformed) recordCode(record) else null)
    }

    private fun recordCode(record: PhdRecord.Malformed): String =
        RECORD_CODE_PREFIX + record.reason.name.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase() +
            record.headerNibble?.let { "_${it.toString(HEX_RADIX)}" }.orEmpty()

    private fun unanswered(): PenReadResult.Failure =
        if (answered) PenReadResult.Malformed else PenReadResult.NotAPen

    /** A first record that is not a PHD short record at all belongs to some other tag. */
    private fun rejectedRecord(record: PhdRecord.Malformed): PenReadResult.Failure =
        if (!answered && record.reason in FOREIGN_REASONS) PenReadResult.NotAPen else PenReadResult.Malformed

    private companion object {
        private const val SELECT_TIMEOUT_MS = 1_000
        private const val TURN_TIMEOUT_MS = 3_000
        private const val SEQUENCE_MODULUS = 16
        private const val HEX_RADIX = 16
        private const val RECORD_CODE_PREFIX = "nfcpen.malformed_record."
        private const val MAX_FAILED_READS = 3
        private const val MAX_EMPTY_POLLS = 40
        private const val MAX_STOPPED_POLLS = 4
        private const val POLL_PAUSE_MS = 50L
        private val FOREIGN_REASONS = setOf(
            PhdRecord.Reason.InvalidHeader,
            PhdRecord.Reason.InvalidTypeLength,
            PhdRecord.Reason.WrongType,
        )
    }
}
