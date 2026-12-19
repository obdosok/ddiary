package com.ddiary.app.full

import com.ddiary.calibration.MeterOffsetLens
import com.ddiary.calibration.UsedCheck
import com.ddiary.cgmdirect.CgmLog
import com.ddiary.common.Clock
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.CalibrationCheck
import com.ddiary.dataf.CalibrationCheckRepository
import com.ddiary.dataf.CheckVerdict
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.SensorReadingRepository
import com.ddiary.dataf.SensorSession
import com.ddiary.dataf.SensorSessionRepository
import com.ddiary.ui.full.calibration.CalibrationModel
import com.ddiary.ui.full.calibration.CalibrationPort
import com.ddiary.ui.full.calibration.CheckKind
import com.ddiary.ui.full.calibration.CorrectionNow
import com.ddiary.ui.full.calibration.FingerstickRow
import java.time.LocalTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private const val MILLIS_PER_MINUTE = 60_000L
private const val CODE_FACTORY_NOW_FAILED = "calibration.factory_now_failed"

/** The system parts of [LiveCalibrationPort]. */
internal class CalibrationPortEnvironment(
    val clock: Clock,
    val offsets: LocalOffsetResolver,
    val log: CgmLog,
    val io: CoroutineDispatcher,
)

/**
 * The calibration UI's port over the `calibration_check` rows of the open session, the latest factory
 * minute and the persistent setting (UI spec 0011). It only reads and flips the exclusion and the
 * setting; the coordinator observes both and recomputes the values (docs/specs/0010-calibration.md
 * items 10 and 12). The correction shown is the lens's offset at the current minute, re-read each minute.
 */
internal class LiveCalibrationPort(
    private val sessions: SensorSessionRepository,
    private val checks: CalibrationCheckRepository,
    private val readings: SensorReadingRepository,
    private val setting: MutableCalibrationSetting,
    private val env: CalibrationPortEnvironment,
) : CalibrationPort {
    private val lens = MeterOffsetLens()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val model: Flow<CalibrationModel> = sessions.observeCurrent()
        .flatMapLatest { session ->
            if (session == null) {
                setting.observeEnabled().map { CalibrationModel(enabled = it) }
            } else {
                val rows = checks.observeSession(session.id)
                combine(rows, setting.observeEnabled(), minuteTicks()) { stored, enabled, _ ->
                    build(session, stored, enabled)
                }
            }
        }
        .flowOn(env.io)

    override suspend fun setExcluded(recordId: String, excluded: Boolean) = checks.setExcluded(recordId, excluded)

    override suspend fun setEnabled(enabled: Boolean) = setting.set(enabled)

    private suspend fun build(
        session: SensorSession,
        rows: List<CalibrationCheck>,
        enabled: Boolean,
    ): CalibrationModel {
        val now = env.offsets.eventTime(env.clock.nowUtcEpochMs())
        val used = rows.filter { it.verdict == CheckVerdict.USED && !it.excluded && it.offsetMgDl != null }
        val correction = if (enabled && used.isNotEmpty()) {
            val checksForLens = used.map { UsedCheck(env.offsets.eventTime(it.checkedAtMs), it.offsetMgDl ?: 0.0) }
            CorrectionNow(
                offsetMgDl = lens.offsetAt(now, checksForLens),
                fromTime = localTime(used.maxOf { it.checkedAtMs }),
                factoryNowMgDl = latestFactory(session.serial),
            )
        } else {
            null
        }
        return CalibrationModel(
            enabled = enabled,
            correction = correction,
            fingersticks = rows.sortedByDescending { it.checkedAtMs }.map(::fingerstick),
        )
    }

    private fun fingerstick(check: CalibrationCheck) = FingerstickRow(
        recordId = check.glucoseRecordId,
        time = localTime(check.checkedAtMs),
        meterMgDl = check.meterMgDl,
        factoryMgDl = check.factoryMgDl,
        kind = check.verdict.toKind(),
        offsetMgDl = check.offsetMgDl.takeIf { check.verdict == CheckVerdict.USED },
        excluded = check.excluded,
    )

    private fun localTime(utcEpochMs: Long): LocalTime {
        val time = env.offsets.eventTime(utcEpochMs)
        return LocalTime.of(time.hour, time.minute)
    }

    private suspend fun latestFactory(serial: String): Double? = try {
        readings.latest(serial)?.factoryMgDl
    } catch (failure: LevelFStorageException) {
        env.log.event(CODE_FACTORY_NOW_FAILED, error = failure)
        null
    }
}

private fun minuteTicks(): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(MILLIS_PER_MINUTE)
    }
}

private fun CheckVerdict.toKind(): CheckKind = when (this) {
    CheckVerdict.USED -> CheckKind.USED
    CheckVerdict.PENDING -> CheckKind.PENDING
    CheckVerdict.FAST_CHANGE -> CheckKind.FAST_CHANGE
    CheckVerdict.NO_SENSOR_DATA -> CheckKind.NO_SENSOR_DATA
    CheckVerdict.TOO_FAR -> CheckKind.TOO_FAR
}
