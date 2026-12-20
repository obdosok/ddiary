package com.ddiary.ui.full.forecast

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import com.ddiary.ui.R as CoreR

private const val MS_PER_HOUR = 3_600_000.0
private const val SAMPLE_WIDTH_DP = 24
private const val SAMPLE_HEIGHT_DP = 8
private const val SAMPLE_STROKE_DP = 2
private const val SAMPLE_DOT_GAP_DP = 6
private const val SAMPLE_DOT_PX = 0.01f

/** The reason text of a state without a forecast; null for Hidden and Success. */
@Composable
internal fun forecastReason(state: ForecastUiState): String? = when (state) {
    ForecastUiState.InsufficientData -> stringResource(R.string.full_forecast_no_model_inputs)
    is ForecastUiState.Stale -> state.minutes?.let { stringResource(R.string.full_forecast_stale, it) }
        ?: stringResource(R.string.full_forecast_stale_unknown)
    ForecastUiState.Unavailable -> stringResource(R.string.full_forecast_unavailable)
    ForecastUiState.Hidden, is ForecastUiState.Success -> null
}

/** Caption, legend and insulin caveat under the chart, or the reason there is no forecast (UI spec 0016). */
@Composable
internal fun forecastCaption(
    state: ForecastUiState,
    overlayOn: Boolean,
    formatter: GlucoseFormatter,
    unit: DisplayUnit,
) {
    if (!overlayOn) return
    val reason = forecastReason(state)
    when {
        reason != null -> Text(
            text = reason,
            style = DdiaryTypography.from(MaterialTheme.typography).meta,
            color = DdiaryColors.from(MaterialTheme.colorScheme).glucoseUnit,
        )
        state is ForecastUiState.Success -> successCaption(state, formatter, unit)
    }
}

@Composable
private fun successCaption(success: ForecastUiState.Success, formatter: GlucoseFormatter, unit: DisplayUnit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val lineDescription = forecastLineDescription(success, formatter, unit)
    Column(modifier = Modifier.semantics { contentDescription = lineDescription }) {
        Text(
            text = stringResource(R.string.full_forecast_caption, success.modelId, success.modelVersion),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
        if (success.lowConfidenceFromMinutes != null) legendRow()
        success.defaultInsulinCurveHours?.let { insulinCaveat(it) }
    }
}

@Composable
private fun legendRow() {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        val sample = colors.glucoseUnit
        Canvas(modifier = Modifier.size(SAMPLE_WIDTH_DP.dp, SAMPLE_HEIGHT_DP.dp)) {
            val gap = SAMPLE_DOT_GAP_DP.dp.toPx()
            val dots = PathEffect.dashPathEffect(floatArrayOf(SAMPLE_DOT_PX, gap))
            drawLine(
                color = sample,
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = SAMPLE_STROKE_DP.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = dots,
            )
        }
        Text(
            text = stringResource(R.string.full_forecast_low_confidence),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun insulinCaveat(hours: Int) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.full_forecast_insulin_default, hours),
            style = typography.meta,
            color = colors.glucoseUnit,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { infoOpen = true }, modifier = Modifier.size(DdiaryDimensions.minTouchTarget)) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_info),
                contentDescription = stringResource(R.string.full_forecast_info_button),
            )
        }
    }
    if (infoOpen) {
        AlertDialog(
            onDismissRequest = { infoOpen = false },
            title = { Text(stringResource(R.string.full_forecast_info_title)) },
            text = { Text(stringResource(R.string.full_forecast_info_body, hours)) },
            confirmButton = {
                TextButton(onClick = { infoOpen = false }) { Text(stringResource(R.string.full_forecast_info_close)) }
            },
        )
    }
}

/** "Forecast, 3 hours, estimated range between 80 and 118 at 14:20": last point only (UI spec 0016 section 7). */
@Composable
internal fun forecastLineDescription(
    state: ForecastUiState.Success,
    formatter: GlucoseFormatter,
    unit: DisplayUnit,
): String {
    val first = state.points.first()
    val last = state.points.last()
    val hours = ((last.timeMs - first.timeMs) / MS_PER_HOUR).roundToInt()
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(last.timeMs))
    return stringResource(
        R.string.full_forecast_line_description,
        hours,
        formatter.formatValue(GlucoseValue.fromMgDl(last.lowMgDl), unit),
        formatter.formatValue(GlucoseValue.fromMgDl(last.highMgDl), unit),
        time,
    )
}
