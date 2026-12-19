package com.ddiary.ui.full.cgm

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.full.R

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR

/** "42 min", "2 h 5 min" or "3 d 4 h"; the ages and the time left of UI spec 0010 share it. */
@Composable
internal fun durationText(minutes: Int): String {
    val total = minutes.coerceAtLeast(0)
    return when {
        total < MINUTES_PER_HOUR -> stringResource(CoreR.string.age_minutes, total)
        total < MINUTES_PER_DAY -> {
            val hours = total / MINUTES_PER_HOUR
            val rest = total % MINUTES_PER_HOUR
            if (rest == 0) {
                stringResource(CoreR.string.age_hours, hours)
            } else {
                stringResource(CoreR.string.age_hours_minutes, hours, rest)
            }
        }
        else -> stringResource(
            R.string.cgm_direct_duration_days_hours,
            total / MINUTES_PER_DAY,
            total % MINUTES_PER_DAY / MINUTES_PER_HOUR,
        )
    }
}

@Composable
internal fun pillText(pill: SensorPill): String = when (pill) {
    is SensorPill.Streaming -> stringResource(R.string.cgm_direct_streaming, durationText(pill.agoMinutes))
    is SensorPill.WarmUp -> stringResource(R.string.cgm_direct_warm_up, durationText(pill.minutesLeft))
    is SensorPill.NoPackets -> stringResource(R.string.cgm_direct_no_packets, durationText(pill.minutes))
    SensorPill.Ended -> stringResource(R.string.cgm_direct_ended)
}

@Composable
internal fun errorText(error: DirectCgmError): String = stringResource(
    when (error) {
        DirectCgmError.Oop2NotInstalled -> R.string.cgm_direct_oop2_missing
        DirectCgmError.Oop2Timeout -> R.string.cgm_direct_error_oop2_timeout
        DirectCgmError.Unsupported -> R.string.cgm_direct_error_unsupported
        DirectCgmError.NotStarted -> R.string.cgm_direct_error_not_started
        DirectCgmError.ScanFailed -> R.string.cgm_direct_error_scan
    },
)
