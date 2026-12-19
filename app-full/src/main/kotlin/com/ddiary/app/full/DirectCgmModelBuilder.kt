package com.ddiary.app.full

import com.ddiary.cgmdirect.CgmLog
import com.ddiary.cgmdirect.Oop2Pin
import com.ddiary.cgmdirect.SensorFamily
import com.ddiary.cgmdirect.SensorLifecycle
import com.ddiary.cgmdirect.SensorPhase
import com.ddiary.cgmdirect.SensorState
import com.ddiary.common.Clock
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.SensorReadingRepository
import com.ddiary.dataf.SensorSession
import com.ddiary.ui.full.cgm.DirectCgmModel
import com.ddiary.ui.full.cgm.LastNfcScan
import com.ddiary.ui.full.cgm.SensorCardModel
import com.ddiary.ui.full.cgm.SensorPill
import java.time.LocalTime

private const val MILLIS_PER_MINUTE = 60_000L
private const val STALE_AFTER_MINUTES = 5
private const val WARM_UP_MINUTES = 60
private const val CODE_LATEST_FAILED = "cgm_direct.latest_reading_failed"

/** Maps the sensor session, the link and the OOP2 pin to the sensor screen's model (UI spec 0010 sections 2-3). */
internal class DirectCgmModelBuilder(
    private val oop2: Oop2Pin,
    private val readings: SensorReadingRepository,
    private val clock: Clock,
    private val offsets: LocalOffsetResolver,
    private val log: CgmLog,
) {
    suspend fun build(
        session: SensorSession?,
        linkPacketMs: Long?,
        scan: LastNfcScan?,
        bluetoothGranted: Boolean,
    ): DirectCgmModel = DirectCgmModel(
        oop2 = oop2.check().toStatus(),
        sensor = session?.let { card(it, clock.nowUtcEpochMs(), linkPacketMs, scan) },
        bluetoothPermissionNeeded = !bluetoothGranted,
    )

    fun localTime(utcEpochMs: Long): LocalTime {
        val time = offsets.eventTime(utcEpochMs)
        return LocalTime.of(time.hour, time.minute)
    }

    private suspend fun card(
        session: SensorSession,
        now: Long,
        linkPacketMs: Long?,
        scan: LastNfcScan?,
    ): SensorCardModel {
        val age = ((now - session.startedAt.utcEpochMs) / MILLIS_PER_MINUTE).toInt().coerceAtLeast(0)
        val lifecycle = SensorLifecycle.from(session.state.toSensorState(), age, session.family.toFamily())
        val newestMs = listOfNotNull(linkPacketMs, latestReadingMs(session.serial)).maxOrNull()
        return SensorCardModel(
            serial = session.serial,
            pill = pill(lifecycle.phase, age, now, newestMs),
            runningMinutes = age,
            timeLeftMinutes = lifecycle.timeLeftMinutes ?: 0,
            lastScan = scan,
        )
    }

    private suspend fun latestReadingMs(serial: String): Long? = try {
        readings.latest(serial)?.time?.utcEpochMs
    } catch (failure: LevelFStorageException) {
        log.event(CODE_LATEST_FAILED, error = failure)
        null
    }

    private fun pill(phase: SensorPhase, age: Int, now: Long, newestMs: Long?): SensorPill = when (phase) {
        SensorPhase.NotStarted, SensorPhase.Expired, SensorPhase.Failed, SensorPhase.Unknown -> SensorPill.Ended
        SensorPhase.WarmUp -> SensorPill.WarmUp((WARM_UP_MINUTES - age).coerceAtLeast(0))
        SensorPhase.Active, SensorPhase.EndingSoon -> {
            val ago = newestMs?.let { ((now - it) / MILLIS_PER_MINUTE).toInt().coerceAtLeast(0) }
            if (ago != null && ago < STALE_AFTER_MINUTES) SensorPill.Streaming(ago) else SensorPill.NoPackets(ago ?: 0)
        }
    }
}

/** `sensor_session.state` holds a `SensorState` name once a scan was recorded; the initial code counts as active. */
private fun String.toSensorState(): SensorState =
    SensorState.entries.firstOrNull { it.name == this } ?: SensorState.Active

private fun String.toFamily(): SensorFamily =
    SensorFamily.entries.firstOrNull { it.code == this } ?: SensorFamily.Unsupported
