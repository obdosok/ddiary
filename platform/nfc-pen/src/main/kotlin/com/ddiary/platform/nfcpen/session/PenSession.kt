package com.ddiary.platform.nfcpen.session

import com.ddiary.domain.insulin.PenScan
import com.ddiary.platform.nfcpen.PenLimits
import com.ddiary.platform.nfcpen.PenReadResult
import com.ddiary.platform.nfcpen.Rejection
import com.ddiary.platform.nfcpen.malformed

/** What the manager does after a pen turn: send an inner APDU (empty hands the turn back) or finish. */
internal sealed interface SessionStep {
    class Send(val inner: ByteArray) : SessionStep

    class Done(val result: PenReadResult) : SessionStep
}

/**
 * The manager state machine of one session, bytes in and bytes out, no I/O (spec 0005 section 5).
 * [onTurn] takes the inner part of each pen record.
 */
internal class PenSession(mapper: ReadingMapper, private val knownCounters: Map<String, Long>) {
    private enum class Phase {
        AwaitAssociation,
        AwaitConfiguration,
        AfterConfiguration,
        AwaitAttributes,
        AwaitSegmentInfo,
        AwaitTransfer,
        Receiving,
        AfterSegment,
        Releasing,
    }

    private val requester = Requester()
    private val handshake = Handshake(requester)
    private val segments = SegmentCollector(mapper, requester)
    private var phase = Phase.AwaitAssociation
    private var turns = 0
    private var complete = false
    private var stopped = false

    /** Segment data reports received so far. */
    var reports = 0
        private set

    /** The result of a read that stopped at a known dose: nothing that happens afterwards changes it. */
    val stoppedResult: PenReadResult.Read?
        get() = if (stopped) read() else null

    /** Where the session rejected the pen, for the redacted failure log (no message content). */
    var rejection: Rejection? = null
        private set

    fun onTurn(inner: ByteArray): SessionStep {
        stoppedResult?.let { return SessionStep.Done(it) }
        turns++
        return try {
            if (turns > PenLimits.MAX_TURNS) malformed()
            val message = PenMessage.parse(inner)
            requester.observe(message)
            dispatch(message)
        } catch (rejected: Rejection) {
            rejection = rejected
            SessionStep.Done(rejected.result)
        }
    }

    private fun dispatch(message: PenMessage): SessionStep = when {
        message is PenMessage.Abort -> if (complete) SessionStep.Done(read()) else malformed()
        message is PenMessage.ReleaseRequest && phase != Phase.Releasing -> run {
            penReleasedIn = "${phase.name}.remaining_${segments.remaining}"
            // A real pen releases on its own once its last segment is sent (D232).
            release(markComplete = phase == Phase.AfterSegment && segments.remaining == 0)
        }
        // A real pen answers with empty turns while its data or its release answer is not ready (D232).
        message is PenMessage.Empty && phase in WAITING_PHASES -> SessionStep.Send(ByteArray(0))
        else -> byPhase(message)
    }

    private fun byPhase(message: PenMessage): SessionStep = when (phase) {
        Phase.AwaitAssociation -> next(Phase.AwaitConfiguration, handshake.associate(message))
        Phase.AwaitConfiguration -> next(Phase.AfterConfiguration, handshake.configure(message))
        Phase.AfterConfiguration -> next(Phase.AwaitAttributes, handshake.requestAttributes())
        Phase.AwaitAttributes -> readAttributes(message)
        Phase.AwaitSegmentInfo -> segments.load(message, knownCounters[handshake.serial]).let { nextSegmentOrRelease() }
        Phase.AwaitTransfer -> segments.confirmTrigger(message).let { next(Phase.Receiving, ByteArray(0)) }
        Phase.Receiving -> receive(message)
        Phase.AfterSegment -> nextSegmentOrRelease()
        Phase.Releasing ->
            if (complete && message.endsRelease()) {
                SessionStep.Done(read())
            } else {
                malformed(releaseCode(penReleasedIn, message))
            }
    }

    private fun readAttributes(message: PenMessage): SessionStep =
        handshake.readAttributes(message)?.let { SessionStep.Send(it) }
            ?: next(Phase.AwaitSegmentInfo, segments.requestInfo())

    private fun receive(message: PenMessage): SessionStep {
        val received = segments.receive(message)
        reports++
        if (received.knownReached) {
            stopped = true
            return release()
        }
        return next(if (received.segmentDone) Phase.AfterSegment else Phase.Receiving, received.acknowledgement)
    }

    private fun nextSegmentOrRelease(): SessionStep =
        segments.nextTrigger()?.let { next(Phase.AwaitTransfer, it) } ?: release(markComplete = true)

    private fun next(to: Phase, inner: ByteArray): SessionStep {
        phase = to
        return SessionStep.Send(inner)
    }

    private fun release(markComplete: Boolean = false): SessionStep {
        if (markComplete) complete = true
        return next(Phase.Releasing, Association.encodeRelease())
    }

    private fun PenMessage.endsRelease(): Boolean =
        this is PenMessage.ReleaseResponse || this is PenMessage.ReleaseRequest

    private fun read(): PenReadResult.Read =
        PenReadResult.Read(PenScan(handshake.model, handshake.serial, segments.readings))

    private var penReleasedIn: String? = null

    private companion object {
        val WAITING_PHASES = setOf(Phase.Receiving, Phase.Releasing)
    }
}

/** Which phase the pen gave up in, or what arrived instead of the release answer; no content (D232). */
private fun releaseCode(releasedIn: String?, message: PenMessage): String =
    releasedIn?.let { "nfcpen.pen_released_in.${it.lowercase()}" } ?: Frames.unexpected(message)
