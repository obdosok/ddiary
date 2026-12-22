package com.ddiary.ui.full.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.TargetRange
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.R
import com.ddiary.ui.screen.settings.settingsCard
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** Full Settings target range row and dialog (UI spec 0014 sections 2, 4 and 7). */
@Composable
fun targetRangeSection(
    state: TargetRangeUiState,
    actions: TargetRangeActions,
    displayUnit: DisplayUnit,
    belowRange: @Composable () -> Unit = {},
) {
    settingsCard {
        targetRangeRow(range = state.range, displayUnit = displayUnit, onClick = actions.onOpen)
        belowRange()
    }
    state.dialog?.let { dialog ->
        targetRangeDialog(dialog = dialog, actions = actions)
    }
}

/** The "Range and alerts" start row summary: "70–180 mg/dL · low: on · high: off" (UI spec 0005, 0014). */
@Composable
fun rangeAlertsSummary(
    range: TargetRange,
    displayUnit: DisplayUnit,
    lowEnabled: Boolean,
    highEnabled: Boolean,
): String {
    val formatter = rememberGlucoseFormatter()
    val on = stringResource(R.string.alert_settings_summary_on)
    val off = stringResource(R.string.alert_settings_summary_off)
    return stringResource(
        R.string.range_alerts_summary,
        stringResource(
            R.string.full_target_range_value,
            formatter.formatValue(range.low, displayUnit),
            formatter.formatValue(range.high, displayUnit),
            formatter.formatUnit(displayUnit),
        ),
        stringResource(R.string.alert_settings_summary, if (lowEnabled) on else off, if (highEnabled) on else off),
    )
}

/** Thin window wrapper; [targetRangeDialogContent] renders the same content without a window. */
@Composable
private fun targetRangeDialog(dialog: TargetRangeDialogState, actions: TargetRangeActions) {
    Dialog(onDismissRequest = actions.onCancel) {
        targetRangeDialogContent(dialog = dialog, actions = actions, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun targetRangeRow(range: TargetRange, displayUnit: DisplayUnit, onClick: () -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = rememberGlucoseFormatter()
    val valueText = stringResource(
        R.string.full_target_range_value,
        formatter.formatValue(range.low, displayUnit),
        formatter.formatValue(range.high, displayUnit),
        formatter.formatUnit(displayUnit),
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Box(
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = stringResource(R.string.full_target_range),
                style = typography.body,
                color = colors.glucoseValue,
            )
        }
        Box(
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(text = valueText, style = typography.body, color = colors.glucoseUnit)
        }
    }
}

/** Display formatter of the `full` Settings content, localized to the resolved app locale. */
@Composable
internal fun rememberGlucoseFormatter(): GlucoseFormatter {
    val locale = LocalConfiguration.current.locales[0]
    val mgDl = stringResource(CoreR.string.manual_glucose_unit_mg_dl)
    val mmolL = stringResource(CoreR.string.manual_glucose_unit_mmol_l)
    return remember(locale, mgDl, mmolL) {
        GlucoseFormatter(locale, UnitLabels(mgDl = mgDl, mmolL = mmolL))
    }
}
