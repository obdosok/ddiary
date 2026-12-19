package com.ddiary.app.full

import com.ddiary.calibration.DirectSensorStore
import com.ddiary.cgmdirect.CgmLog
import com.ddiary.cgmdirect.DirectCgmEvent
import com.ddiary.cgmdirect.Oop2Pin
import com.ddiary.cgmdirect.Oop2Trust
import com.ddiary.cgmdirect.RefusalReason
import com.ddiary.cgmdirect.SensorTransportStore
import com.ddiary.common.Clock
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.ui.full.cgm.DirectCgmError
import com.ddiary.ui.full.cgm.DirectCgmModel
import com.ddiary.ui.full.cgm.DirectCgmSensorPort
import com.ddiary.ui.full.cgm.LastNfcScan
import com.ddiary.ui.full.cgm.Oop2Status
import com.ddiary.ui.full.cgm.ScanOutcome
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.withContext

private const val MILLIS_PER_MINUTE = 60_000L
private const val CODE_RELEASE_FAILED = "cgm_direct.release_failed"

/** What the port needs from the NFC reader of `:cgm-direct`, per tag type [T]. */
internal interface SensorReader<T> {
    fun read(tag: T): List<DirectCgmEvent>

    /** Null when streaming is enabled; otherwise why not. */
    fun enableStreaming(tag: T): RefusalReason?
}

/** The system parts of the port. */
internal class CgmPortEnvironment(
    val clock: Clock,
    val offsets: LocalOffsetResolver,
    val log: CgmLog,
    val bluetoothGranted: () -> Boolean,
    val io: CoroutineDispatcher,
)

/** The `:cgm-direct` and `:data-f` pieces the port reads and writes. */
internal class CgmPortParts<T>(
    val reader: SensorReader<T>,
    val oop2: Oop2Pin,
    val transport: SensorTransportStore,
    val store: DirectSensorStore,
    val events: DirectCgmEventPipe,
    val stream: StreamHost,
)

/**
 * The sensor screen's port over the reader, the stream, the transport store and the OOP2 pin
 * (UI spec 0010; ADR 0011 Section 6). A scan only reads: its events reach `:data-f` and Level A when
 * the serial is already confirmed, or after the takeover dialog was confirmed and streaming enabled.
 */
internal class LiveDirectCgmSensorPort<T : Any>(
    private val parts: CgmPortParts<T>,
    private val env: CgmPortEnvironment,
) : DirectCgmSensorPort {
    private class Pending<T>(val serial: String, val tag: T, val events: List<DirectCgmEvent>)

    private val handoff = TagHandoff<T>(env.clock)
    private val refresh = MutableStateFlow(0)
    private val lastScan = MutableStateFlow<LastNfcScan?>(null)
    private val opens = Channel<Unit>(Channel.CONFLATED)
    private var pending: Pending<T>? = null

    /** One element each time a tag read with no sensor confirmed asks to open the sensor screen. */
    val openRequests: Flow<Unit> = opens.receiveAsFlow()

    private val models = DirectCgmModelBuilder(parts.oop2, parts.store.readings, env.clock, env.offsets, env.log)

    override val model: Flow<DirectCgmModel> = combine(
        parts.store.sessions.observeCurrent(),
        parts.events.link,
        lastScan,
        trigger(refresh),
    ) { session, link, scan, _ -> Triple(session, link, scan) }
        .map { (session, link, scan) ->
            models.build(session, link?.lastPacketTimeUtcMs, scan, env.bluetoothGranted())
        }
        .flowOn(env.io)

    /** The reader-mode callback of the Libre reader; true when it consumed the tag. */
    fun onTag(tag: T) {
        if (handoff.give(tag)) return
        if (confirmedSerial() == null) {
            handoff.stash(tag)
            opens.trySend(Unit)
        }
    }

    /** Re-reads the Bluetooth permission and OOP2 line, for example after the permission dialog. */
    fun refresh() {
        refresh.value += 1
    }

    /** After the Bluetooth permission dialog: shows the new permission state and starts the session when it can run. */
    fun onBluetoothPermissionResult() {
        refresh()
        parts.stream.resume()
    }

    override suspend fun scan(onTagRead: () -> Unit): ScanOutcome {
        val tag = handoff.await()
        onTagRead()
        return withContext(env.io) { process(tag, parts.reader.read(tag)) }
    }

    override suspend fun takeOver(serial: String): ScanOutcome = withContext(env.io) {
        val waiting = pending?.takeIf { it.serial == serial }
            ?: return@withContext ScanOutcome.Failed(DirectCgmError.ScanFailed)
        val refusal = parts.reader.enableStreaming(waiting.tag)
        if (refusal != null) return@withContext ScanOutcome.Failed(refusal.toError())
        pending = null
        accept(waiting.events).also { parts.stream.resume() }
    }

    override suspend fun release() {
        withContext(env.io) {
            parts.stream.stop()
            try {
                parts.transport.clear()
            } catch (e: IOException) {
                env.log.event(CODE_RELEASE_FAILED, error = e)
            }
            try {
                parts.store.sessions.observeCurrent().firstOrNull()
                    ?.let { parts.store.sessions.end(it.serial, env.offsets.eventTime(env.clock.nowUtcEpochMs())) }
            } catch (e: LevelFStorageException) {
                env.log.event(CODE_RELEASE_FAILED, error = e)
            }
            parts.events.forgetLink()
            lastScan.value = null
            pending = null
            refresh()
        }
    }

    override suspend fun trustNewOop2Signature() {
        withContext(env.io) { parts.oop2.trustCurrent() }
        refresh()
    }

    private suspend fun process(tag: T, events: List<DirectCgmEvent>): ScanOutcome {
        val refused = events.filterIsInstance<DirectCgmEvent.Refused>().firstOrNull()
        val scanned = events.filterIsInstance<DirectCgmEvent.SensorScanned>().firstOrNull()
        return when {
            refused != null -> ScanOutcome.Failed(refused.reason.toError())
            scanned == null -> ScanOutcome.Failed(DirectCgmError.ScanFailed)
            scanned.serial.value == confirmedSerial() -> accept(events)
            else -> {
                pending = Pending(scanned.serial.value, tag, events)
                ScanOutcome.NeedsTakeover(scanned.serial.value)
            }
        }
    }

    private suspend fun accept(events: List<DirectCgmEvent>): ScanOutcome {
        parts.events.handle(events)
        val points = events.filterIsInstance<DirectCgmEvent.Backfill>().sumOf { it.readings.size }
        lastScan.value = LastNfcScan(models.localTime(env.clock.nowUtcEpochMs()), points)
        return ScanOutcome.Done(points)
    }

    private fun confirmedSerial(): String? = try {
        parts.transport.load()?.serial?.value
    } catch (expected: IOException) {
        null
    }
}

private fun trigger(refresh: Flow<Int>): Flow<Int> = combine(
    refresh,
    flow {
        while (true) {
            emit(Unit)
            delay(MILLIS_PER_MINUTE)
        }
    },
) { count, _ -> count }

internal fun Oop2Trust.toStatus(): Oop2Status = when (this) {
    Oop2Trust.Trusted -> Oop2Status.Pinned
    is Oop2Trust.SignatureChanged -> Oop2Status.SignatureChanged
    Oop2Trust.NotInstalled, Oop2Trust.StorageFailed -> Oop2Status.NotInstalled
}

internal fun RefusalReason.toError(): DirectCgmError = when (this) {
    RefusalReason.Oop2Unavailable -> DirectCgmError.Oop2NotInstalled
    RefusalReason.Oop2Refused, RefusalReason.Timeout, RefusalReason.Busy -> DirectCgmError.Oop2Timeout
    RefusalReason.UnsupportedSensor, RefusalReason.SensorFailed -> DirectCgmError.Unsupported
    RefusalReason.NotStarted -> DirectCgmError.NotStarted
    RefusalReason.TagReadFailed, RefusalReason.CorruptImage, RefusalReason.Oop2SignatureChanged,
    RefusalReason.StorageFailed -> DirectCgmError.ScanFailed
}
