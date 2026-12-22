package com.ddiary.ui.full.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R
import com.ddiary.ui.full.settings.rememberGlucoseFormatter

@Composable
internal fun rememberModelInput(): ModelInput {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = rememberGlucoseFormatter()
    return remember(locale, formatter) { ModelInput(formatter, locale) }
}

/** "2.2 mmol/L per U" or "3.4 mmol/L per g" in the user's unit. */
@Composable
internal fun convertedValueText(mgDl: Double, unit: DisplayUnit, kind: ConvertedKind): String {
    val input = rememberModelInput()
    val unitLabel = rememberGlucoseFormatter().formatUnit(unit)
    val res = if (kind == ConvertedKind.ISF) R.string.model_params_isf_value else R.string.model_params_carb_value
    return stringResource(res, input.convertedText(mgDl, unit, kind), unitLabel)
}

/** "5 h", "1 h 30 min" or "45 min". */
@Composable
internal fun durationText(minutes: Double): String {
    val whole = rememberModelInput().minutes(minutes)
    val hours = whole / MINUTES_PER_HOUR
    val rest = whole % MINUTES_PER_HOUR
    return when {
        hours == 0 -> stringResource(R.string.model_params_duration_minutes, rest)
        rest == 0 -> stringResource(R.string.model_params_duration_hours, hours)
        else -> stringResource(R.string.model_params_duration_hours_minutes, hours, rest)
    }
}

/** "peak 55 min · duration 5 h". */
@Composable
internal fun timingText(peakMinutes: Double, durationMinutes: Double): String =
    stringResource(
        R.string.model_params_timing_value,
        rememberModelInput().minutes(peakMinutes),
        durationText(durationMinutes),
    )

@Composable
internal fun emptyingLabel(kind: EmptyingKind): String = stringResource(
    when (kind) {
        EmptyingKind.SOLID_RATE -> R.string.model_params_emptying_solid
        EmptyingKind.LIQUID_RATE -> R.string.model_params_emptying_liquid
        EmptyingKind.SOLID_LAG -> R.string.model_params_emptying_lag
    },
)

/** "120 kcal/h" or "30 min". */
@Composable
internal fun emptyingValueText(kind: EmptyingKind, value: Double): String = stringResource(
    if (kind == EmptyingKind.SOLID_LAG) {
        R.string.model_params_emptying_lag_value
    } else {
        R.string.model_params_emptying_rate_value
    },
    rememberModelInput().minutes(value),
)

@Composable
internal fun originText(origin: ModelOrigin?, defaultRes: Int, noneRes: Int): String = when (origin) {
    ModelOrigin.DEFAULT -> stringResource(defaultRes)
    ModelOrigin.MANUAL -> stringResource(R.string.model_params_origin_manual)
    null -> stringResource(noneRes)
}

private const val MINUTES_PER_HOUR = 60
