package com.ddiary.ui.full.calibration

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.R
import com.ddiary.ui.full.settings.rememberGlucoseFormatter
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val PROGRESS_SIZE = 16.dp
private val PROGRESS_STROKE = 2.dp

/**
 * The "Meter calibration" card of UI spec 0011 section 3 below the sensor card: what was applied and
 * the fingersticks of this sensor. It states facts only and never suggests an action.
 */
@Composable
fun calibrationCard(state: CalibrationUiState, unit: DisplayUnit, actions: CalibrationActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = rememberGlucoseFormatter()
    val model = state.model
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(DdiaryDimensions.space3),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        Text(
            text = stringResource(R.string.calibration_card_title),
            style = typography.title,
            color = colors.glucoseValue,
            modifier = Modifier.semantics { heading() },
        )
        val correction = model.correction
        when {
            !model.enabled -> Text(
                text = stringResource(R.string.calibration_off),
                style = typography.body,
                color = colors.glucoseUnit,
            )
            correction == null -> Text(
                text = stringResource(R.string.calibration_none_yet),
                style = typography.body,
                color = colors.glucoseUnit,
            )
            else -> {
                Text(
                    text = stringResource(
                        R.string.calibration_now,
                        formatter.correctionText(correction.offsetMgDl, unit),
                        correction.fromTime.clockText(),
                    ),
                    style = typography.body,
                    color = colors.glucoseValue,
                )
                correction.factoryNowMgDl?.let { factory ->
                    Text(
                        text = stringResource(R.string.calibration_factory_now, formatter.valueText(factory, unit)),
                        style = typography.meta,
                        color = colors.glucoseUnit,
                    )
                }
            }
        }
        if (model.enabled) {
            model.fingersticks.forEach { row ->
                fingerstickRow(row, unit, row.recordId in state.updating, actions)
            }
        }
    }
}

@Composable
private fun fingerstickRow(row: FingerstickRow, unit: DisplayUnit, updating: Boolean, actions: CalibrationActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val formatter = rememberGlucoseFormatter()
    val spoken = spokenRow(row, formatter, unit)
    Column(modifier = Modifier.fillMaxWidth().padding(top = DdiaryDimensions.space2)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DdiaryDimensions.minTouchTarget)
                .clickable { actions.onOpenFingerstick(row.recordId) }
                .semantics(mergeDescendants = true) { contentDescription = spoken },
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Text(text = valuesText(row, formatter, unit), style = typography.body, color = colors.glucoseValue)
            if (updating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(PROGRESS_SIZE).testTag("calibration-updating-${row.recordId}"),
                    strokeWidth = PROGRESS_STROKE,
                )
            } else {
                statusChip(chipText(row, formatter, unit))
            }
        }
        useSwitch(checked = !row.excluded, onChange = { actions.onUseChanged(row.recordId, it) })
    }
}

/** The chip carries its words, never colour alone (UI spec 0011 section 7). */
@Composable
private fun statusChip(text: String) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = text,
        style = typography.label,
        color = colors.glucoseValue,
        modifier = Modifier
            .clip(RoundedCornerShape(DdiaryDimensions.space3))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = DdiaryDimensions.space2, vertical = DdiaryDimensions.space1),
    )
}

@Composable
private fun useSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.calibration_use_switch),
            style = typography.meta,
            color = colors.glucoseUnit,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
