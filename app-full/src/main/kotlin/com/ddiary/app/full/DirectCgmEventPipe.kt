package com.ddiary.app.full

import com.ddiary.calibration.DirectCgmPipeline
import com.ddiary.calibration.DirectMinute
import com.ddiary.calibration.DirectSessionStart
import com.ddiary.cgmdirect.CgmLog
import com.ddiary.cgmdirect.DirectCgmEvent
import com.ddiary.cgmdirect.DirectCgmSink
import com.ddiary.cgmdirect.LinkStatus
import com.ddiary.cgmdirect.SensorFamily
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.dataf.SensorSessionRepository
import com.ddiary.domain.EventTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val MILLIS_PER_MINUTE = 60_000L
private const val TREND_MINUTES = 16
private const val CODE_STATE_FAILED = "cgm_direct.session_state_failed"

/** The last link status the stream reported; times only, no serial. */
internal data class LinkSnapshot(val status: LinkStatus, val lastPacketTimeUtcMs: Long?)

/**
 * Feeds `:cgm-direct` events into `:calibration`'s pipeline (ADR 0011 Section 2): a scan opens the
 * session and records its state, readings go to `DirectCgmPipeline`, link states are kept for the
 * sensor screen. One mutex orders the stream's events with the events of a scan.
 */
internal class DirectCgmEventPipe(
    private val pipeline: DirectCgmPipeline,
    private val sessions: SensorSessionRepository,
    private val offsets: LocalOffsetResolver,
    private val log: CgmLog,
) {
    private val mutex = Mutex()
    private val mutableLink = MutableStateFlow<LinkSnapshot?>(null)
    val link: StateFlow<LinkSnapshot?> = mutableLink.asStateFlow()

    suspend fun handle(events: List<DirectCgmEvent>) = mutex.withLock { events.forEach { apply(it) } }

    /** The sink the stream job writes to; events are applied in order by [scope]. */
    fun sink(scope: CoroutineScope): DirectCgmSink {
        val inbox = Channel<DirectCgmEvent>(Channel.UNLIMITED)
        scope.launch { for (event in inbox) handle(listOf(event)) }
        return DirectCgmSink { inbox.trySend(it) }
    }

    fun forgetLink() {
        mutableLink.value = null
    }

    private suspend fun apply(event: DirectCgmEvent) {
        when (event) {
            is DirectCgmEvent.SensorScanned -> startSession(event)
            is DirectCgmEvent.MinuteReading -> pipeline.onMinutes(listOf(event.toMinute(offsets, ReadingOrigin.BLE)))
            is DirectCgmEvent.Backfill -> pipeline.onMinutes(event.toMinutes(offsets))
            is DirectCgmEvent.LinkState -> mutableLink.value = LinkSnapshot(event.status, event.lastPacketTimeUtcMs)
            is DirectCgmEvent.Refused -> Unit
        }
    }

    private suspend fun startSession(event: DirectCgmEvent.SensorScanned) {
        val started = event.captureTimeUtcMs - event.sensorAgeMinutes * MILLIS_PER_MINUTE
        pipeline.onSessionStarted(
            DirectSessionStart(event.serial.value, event.family.code, offsets.eventTime(started)),
        )
        try {
            sessions.updateState(event.serial.value, event.state.name, offsets.eventTime(event.captureTimeUtcMs))
        } catch (failure: LevelFStorageException) {
            log.event(CODE_STATE_FAILED, error = failure)
        }
    }
}

internal fun LocalOffsetResolver.eventTime(utcEpochMs: Long) = EventTime(utcEpochMs, offsetSecondsAt(utcEpochMs))

/** The opaque family code stored in `sensor_session.family` ([docs/specs/0009-data-f.md]). */
internal val SensorFamily.code: String
    get() = when (this) {
        SensorFamily.Libre2 -> "libre2"
        SensorFamily.Libre2Plus -> "libre2plus"
        SensorFamily.Unsupported -> "unsupported"
    }

internal fun DirectCgmEvent.MinuteReading.toMinute(offsets: LocalOffsetResolver, origin: ReadingOrigin) =
    DirectMinute(serial.value, sensorMinute, offsets.eventTime(timeUtcMs), factoryMgDl, origin)

/** The newest [TREND_MINUTES] sensor minutes of a scan are the trend ring, the older ones the history ring. */
internal fun DirectCgmEvent.Backfill.toMinutes(offsets: LocalOffsetResolver): List<DirectMinute> {
    val newest = readings.maxOfOrNull { it.sensorMinute } ?: return emptyList()
    return readings.map {
        val isTrend = it.sensorMinute > newest - TREND_MINUTES
        it.toMinute(offsets, if (isTrend) ReadingOrigin.NFC_TREND else ReadingOrigin.NFC_HISTORY)
    }
}
