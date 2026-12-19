package com.ddiary.ui.full.calibration

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")
private const val MINUS = '−'
private const val PLUS = '+'

internal fun LocalTime.clockText(): String = TIME_FORMAT.format(this)

internal fun GlucoseFormatter.valueText(mgDl: Double, unit: DisplayUnit): String =
    formatValue(GlucoseValue.fromMgDl(mgDl), unit)

/** Signed value with its unit, for example "−22 mg/dL". */
internal fun GlucoseFormatter.correctionText(offsetMgDl: Double, unit: DisplayUnit): String =
    formatDelta(offsetMgDl, unit) + " " + formatUnit(unit)

@Composable
internal fun chipText(row: FingerstickRow, formatter: GlucoseFormatter, unit: DisplayUnit): String = when {
    row.excluded -> stringResource(R.string.calibration_excluded)
    else -> when (row.kind) {
        CheckKind.USED ->
            stringResource(R.string.calibration_used, formatter.formatDelta(row.offsetMgDl ?: 0.0, unit))
        CheckKind.PENDING -> stringResource(R.string.calibration_pending)
        CheckKind.FAST_CHANGE -> stringResource(R.string.calibration_fast_change)
        CheckKind.NO_SENSOR_DATA -> stringResource(R.string.calibration_no_sensor_data)
        CheckKind.TOO_FAR -> stringResource(R.string.calibration_too_far)
    }
}

@Composable
internal fun valuesText(row: FingerstickRow, formatter: GlucoseFormatter, unit: DisplayUnit): String {
    val meter = formatter.valueText(row.meterMgDl, unit)
    return if (row.factoryMgDl == null) {
        stringResource(R.string.calibration_row_values_no_sensor, row.time.clockText(), meter)
    } else {
        val factory = formatter.valueText(row.factoryMgDl, unit)
        stringResource(R.string.calibration_row_values, row.time.clockText(), meter, factory)
    }
}

/** One sentence per list row (UI spec 0011 section 7). */
@Composable
internal fun spokenRow(row: FingerstickRow, formatter: GlucoseFormatter, unit: DisplayUnit): String {
    val status = spokenStatus(row, formatter, unit)
    val meter = formatter.valueText(row.meterMgDl, unit)
    return if (row.factoryMgDl == null) {
        stringResource(R.string.calibration_spoken_row_no_sensor, row.time.clockText(), meter, status)
    } else {
        stringResource(
            R.string.calibration_spoken_row,
            row.time.clockText(),
            meter,
            formatter.valueText(row.factoryMgDl, unit),
            status,
        )
    }
}

@Composable
private fun spokenStatus(row: FingerstickRow, formatter: GlucoseFormatter, unit: DisplayUnit): String = when {
    row.excluded -> stringResource(R.string.calibration_spoken_excluded)
    else -> when (row.kind) {
        CheckKind.USED -> stringResource(
            R.string.calibration_spoken_used,
            spokenSigned(row.offsetMgDl ?: 0.0, formatter, unit),
        )
        CheckKind.PENDING -> stringResource(R.string.calibration_spoken_pending)
        CheckKind.FAST_CHANGE -> stringResource(R.string.calibration_spoken_fast_change)
        CheckKind.NO_SENSOR_DATA -> stringResource(R.string.calibration_spoken_no_sensor_data)
        CheckKind.TOO_FAR -> stringResource(R.string.calibration_spoken_too_far)
    }
}

@Composable
private fun spokenSigned(offsetMgDl: Double, formatter: GlucoseFormatter, unit: DisplayUnit): String {
    val signed = formatter.formatDelta(offsetMgDl, unit)
    val magnitude = signed.trimStart(PLUS, MINUS)
    return when {
        signed.startsWith(MINUS) -> stringResource(R.string.full_trend_minus, magnitude)
        signed.startsWith(PLUS) -> stringResource(R.string.full_trend_plus, magnitude)
        else -> magnitude
    }
}
