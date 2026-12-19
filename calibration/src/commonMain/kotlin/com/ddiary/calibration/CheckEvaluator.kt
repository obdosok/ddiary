package com.ddiary.calibration

import com.ddiary.dataf.CalibrationCheck
import com.ddiary.dataf.CalibrationCheckRepository
import com.ddiary.dataf.CheckVerdict
import com.ddiary.dataf.SensorSession
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime

/**
 * Keeps the `calibration_check` rows of one session in step with its fingersticks (spec 0010 items 2, 4 and 11):
 * a new, edited or still pending check is evaluated, a settled one is left alone, and the row of a deleted
 * fingerstick is removed. A row is written with `upsertKeepingExclusion`, so the user's exclusion is kept
 * even when it is made during the pass. Throws `LevelFStorageException`.
 */
internal class CheckEvaluator(
    private val store: DirectSensorStore,
    private val checks: CalibrationCheckRepository,
    private val meterLens: MeterOffsetLens = MeterOffsetLens(),
) {
    suspend fun sync(
        session: SensorSession,
        sticks: List<GlucoseReading>,
        stored: List<CalibrationCheck>,
        now: EventTime,
    ): List<CalibrationCheck> {
        val byRecord = stored.associateBy { it.glucoseRecordId }
        val rows = sticks.map { stick ->
            val existing = byRecord[stick.id]
            val settled = existing != null && isSettled(existing, stick)
            val row = if (settled) checkNotNull(existing) else evaluate(session, stick, existing, now)
            if (row != existing) checks.upsertKeepingExclusion(row)
            row
        }
        val kept = sticks.map { it.id }.toSet()
        stored.filter { it.glucoseRecordId !in kept }.forEach { checks.deleteByRecord(it.glucoseRecordId) }
        return rows
    }

    private fun isSettled(row: CalibrationCheck, stick: GlucoseReading): Boolean =
        row.verdict != CheckVerdict.PENDING &&
            row.methodVersion == MeterOffsetMethod.VERSION &&
            row.checkedAtMs == stick.eventTime.utcEpochMs &&
            row.meterMgDl == stick.value.mgDl

    private suspend fun evaluate(
        session: SensorSession,
        stick: GlucoseReading,
        existing: CalibrationCheck?,
        now: EventTime,
    ): CalibrationCheck {
        val checkMs = stick.eventTime.utcEpochMs
        val minutes = if (now.utcEpochMs < checkMs + DECISION_DELAY_MS) {
            emptyList()
        } else {
            store.readings.readBetween(session.serial, checkMs - RATE_WINDOW_MS, checkMs + RATE_WINDOW_MS + 1)
                .map { FactoryMinute(it.time, it.factoryMgDl) }
        }
        val verdict = meterLens.evaluate(MeterCheck(stick.value.mgDl, stick.eventTime), minutes, now)
        val base = CalibrationCheck(
            glucoseRecordId = stick.id,
            sessionId = session.id,
            checkedAtMs = checkMs,
            meterMgDl = stick.value.mgDl,
            factoryMgDl = null,
            rateMgDlPerMin = null,
            verdict = CheckVerdict.PENDING,
            excluded = existing?.excluded ?: false,
            offsetMgDl = null,
            methodVersion = MeterOffsetMethod.VERSION,
        )
        return when (verdict) {
            MeterCheckVerdict.Pending -> base
            is MeterCheckVerdict.NoSensorData -> base.copy(
                verdict = CheckVerdict.NO_SENSOR_DATA,
                factoryMgDl = verdict.pairedFactoryMgDl,
                rateMgDlPerMin = verdict.rateMgDlPerMin,
            )
            is MeterCheckVerdict.FastChange -> base.copy(
                verdict = CheckVerdict.FAST_CHANGE,
                factoryMgDl = verdict.pairedFactoryMgDl,
                rateMgDlPerMin = verdict.rateMgDlPerMin,
            )
            is MeterCheckVerdict.TooFar -> base.copy(
                verdict = CheckVerdict.TOO_FAR,
                factoryMgDl = verdict.pairedFactoryMgDl,
                rateMgDlPerMin = verdict.rateMgDlPerMin,
            )
            is MeterCheckVerdict.Used -> base.copy(
                verdict = CheckVerdict.USED,
                factoryMgDl = verdict.pairedFactoryMgDl,
                rateMgDlPerMin = verdict.rateMgDlPerMin,
                offsetMgDl = verdict.offsetMgDl,
            )
        }
    }

    companion object {
        const val DECISION_DELAY_MS = MeterOffsetMethod.DECISION_DELAY_MINUTES * 60_000L
        private const val RATE_WINDOW_MS = MeterOffsetMethod.RATE_WINDOW_MINUTES * 60_000L

        /** The used, non-excluded checks of [rows], oldest first; none while the setting is off. */
        fun usedChecks(rows: List<CalibrationCheck>, enabled: Boolean): List<UsedCheck> =
            if (!enabled) {
                emptyList()
            } else {
                rows.filter { it.verdict == CheckVerdict.USED && !it.excluded }
                    .mapNotNull { row -> row.offsetMgDl?.let { UsedCheck(EventTime(row.checkedAtMs, 0), it) } }
                    .sortedBy { it.time.utcEpochMs }
            }
    }
}
