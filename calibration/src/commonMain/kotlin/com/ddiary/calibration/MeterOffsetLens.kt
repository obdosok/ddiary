package com.ddiary.calibration

import com.ddiary.domain.EventTime
import kotlin.math.abs
import kotlin.math.pow

/**
 * Pure meter offset lens (docs/specs/0010-calibration.md items 3-8, method [MeterOffsetMethod]).
 * All math is Double and nothing is rounded.
 *
 * It holds no state and knows one sensor session only: the caller passes that session's minutes and
 * checks, so nothing carries across sessions. Excluded checks and the on/off setting are the
 * caller's job (T08.9): [offsetAt] uses exactly the used checks it is given.
 */
class MeterOffsetLens {
    /**
     * Judges [check] against the factory [minutes] of its session at time [now]. The order is
     * `Pending`, `NoSensorData`, `FastChange`, `TooFar`. The paired minute is the nearest one within
     * ±5 minutes (the earlier on a tie); the rate is the least-squares slope of the minutes within
     * ±15 minutes; both windows include their ends and the guard and the limit are strict (`>`).
     */
    fun evaluate(check: MeterCheck, minutes: List<FactoryMinute>, now: EventTime): MeterCheckVerdict {
        val checkMs = check.time.utcEpochMs
        val decidedAtMs = checkMs + MeterOffsetMethod.DECISION_DELAY_MINUTES * MS_PER_MINUTE
        return if (now.utcEpochMs < decidedAtMs) MeterCheckVerdict.Pending else decide(check, minutes)
    }

    private fun decide(check: MeterCheck, minutes: List<FactoryMinute>): MeterCheckVerdict {
        val checkMs = check.time.utcEpochMs
        val finite = minutes.filter { it.mgDl.isFinite() }
        val paired = finite
            .filter { abs(it.time.utcEpochMs - checkMs) <= MeterOffsetMethod.PAIRING_WINDOW_MINUTES * MS_PER_MINUTE }
            .minWithOrNull(compareBy({ abs(it.time.utcEpochMs - checkMs) }, { it.time.utcEpochMs }))
        val window = finite
            .filter { abs(it.time.utcEpochMs - checkMs) <= MeterOffsetMethod.RATE_WINDOW_MINUTES * MS_PER_MINUTE }
        val rate = if (window.size >= 2) slopePerMinute(window, checkMs) else null
        return when {
            paired == null || rate == null -> MeterCheckVerdict.NoSensorData(paired?.mgDl, rate)
            abs(rate) > MeterOffsetMethod.RATE_GUARD_MG_DL_PER_MIN -> MeterCheckVerdict.FastChange(paired.mgDl, rate)
            abs(check.meterMgDl - paired.mgDl) > MeterOffsetMethod.SANITY_LIMIT_MG_DL ->
                MeterCheckVerdict.TooFar(paired.mgDl, rate)
            else -> MeterCheckVerdict.Used(
                offsetMgDl = (check.meterMgDl - paired.mgDl)
                    .coerceIn(MeterOffsetMethod.OFFSET_MIN_MG_DL, MeterOffsetMethod.OFFSET_MAX_MG_DL),
                pairedFactoryMgDl = paired.mgDl,
                rateMgDlPerMin = rate,
            )
        }
    }

    /**
     * The offset in mg/dL at [time] from one session's [usedChecks] in any order; 0 with none that applies.
     *
     * The newest check after [time] and less than 2 hours later (gap `g`, weight `w = 1 - g/2h`; a gap of
     * exactly 2 hours has weight 0 and does not count) blends its offset with the offset that applied
     * before it: `w * offset + (1 - w) * offsetAt(time, checks without it)`. Later checks inside the window
     * are blended the same way, one at a time, so nothing starts from 0 and the result stays between the
     * values it blends. With no such check, the forward value applies: the newest check at or before
     * [time], offset times `0.5^(hours/12)`.
     */
    fun offsetAt(time: EventTime, usedChecks: List<UsedCheck>): Double {
        val at = time.utcEpochMs
        val fadeMs = MeterOffsetMethod.BACKWARD_FADE_HOURS * MS_PER_HOUR
        val later = usedChecks
            .filter { it.time.utcEpochMs > at && (it.time.utcEpochMs - at) < fadeMs }
            .maxByOrNull { it.time.utcEpochMs }
        return if (later == null) {
            forwardOffsetAt(at, usedChecks)
        } else {
            val weight = 1.0 - (later.time.utcEpochMs - at) / fadeMs
            val before = usedChecks.filter { it.time.utcEpochMs != later.time.utcEpochMs }
            weight * later.offsetMgDl + (1.0 - weight) * offsetAt(time, before)
        }
    }

    private fun forwardOffsetAt(at: Long, usedChecks: List<UsedCheck>): Double {
        val forward = usedChecks.filter { it.time.utcEpochMs <= at }.maxByOrNull { it.time.utcEpochMs }
        return if (forward == null) {
            0.0
        } else {
            val hours = (at - forward.time.utcEpochMs) / MS_PER_HOUR
            forward.offsetMgDl * 0.5.pow(hours / MeterOffsetMethod.FORWARD_HALF_LIFE_HOURS)
        }
    }

    // Time is centered on the check so a symmetric window has mean 0 and a clean ramp gives its exact slope.
    private fun slopePerMinute(window: List<FactoryMinute>, checkMs: Long): Double? {
        val xs = window.map { (it.time.utcEpochMs - checkMs) / MS_PER_MINUTE }
        val meanX = xs.average()
        val meanY = window.map { it.mgDl }.average()
        var sxy = 0.0
        var sxx = 0.0
        for (index in window.indices) {
            val dx = xs[index] - meanX
            sxy += dx * (window[index].mgDl - meanY)
            sxx += dx * dx
        }
        return if (sxx > 0.0) sxy / sxx else null
    }

    private companion object {
        const val MS_PER_MINUTE = 60_000.0
        const val MS_PER_HOUR = 3_600_000.0
    }
}
