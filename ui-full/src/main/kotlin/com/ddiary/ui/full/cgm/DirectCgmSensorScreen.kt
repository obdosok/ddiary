package com.ddiary.ui.full.cgm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.format.DateTimeFormatter

private const val STREAMING_DOT_ARGB = 0xFF2E8B57
private val DOT_SIZE = DdiaryDimensions.space3
private val BUTTON_MIN_HEIGHT = DdiaryDimensions.minTouchTarget

/**
 * Sensor setup and status screen of UI spec 0010; shows no advice. [belowSensorCard] is the calibration
 * card of UI spec 0011.
 */
@Composable
fun directCgmSensorScreen(
    state: DirectCgmUiState,
    actions: DirectCgmActions,
    modifier: Modifier = Modifier,
    belowSensorCard: (@Composable () -> Unit)? = null,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val sensor = state.model.sensor
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        Text(
            text = stringResource(R.string.cgm_direct_row_title),
            style = typography.title,
            color = colors.glucoseValue,
            modifier = Modifier.semantics { heading() },
        )
        oop2Line(state.model.oop2, actions)
        if (state.model.bluetoothPermissionNeeded) permissionLine(actions)
        state.error?.let { errorLine(it, actions) }
        scanProgressLine(state.scan)
        if (sensor == null) {
            Text(
                text = stringResource(R.string.cgm_direct_not_set_up),
                style = typography.body,
                color = colors.glucoseValue,
            )
            Text(
                text = stringResource(R.string.cgm_direct_scan_hint),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        } else {
            sensorCard(sensor)
            belowSensorCard?.invoke()
        }
        directCgmButtons(sensor, actions)
    }
    state.dialog?.let { directCgmDialog(it, actions) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun oop2Line(status: Oop2Status, actions: DirectCgmActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val text = when (status) {
        Oop2Status.Pinned -> R.string.cgm_direct_oop2_ok
        Oop2Status.NotInstalled -> R.string.cgm_direct_oop2_missing
        Oop2Status.SignatureChanged -> R.string.cgm_direct_oop2_changed
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(text), style = typography.meta, color = colors.glucoseUnit)
        if (status == Oop2Status.SignatureChanged) {
            TextButton(onClick = actions.onReviewOop2, modifier = Modifier.heightIn(min = BUTTON_MIN_HEIGHT)) {
                Text(text = stringResource(com.ddiary.ui.R.string.sources_review), style = typography.label)
            }
        }
    }
}

@Composable
private fun permissionLine(actions: DirectCgmActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.cgm_direct_permission_needed),
            style = typography.body,
            color = colors.warning,
            modifier = Modifier.weight(1f),
        )
        Button(onClick = actions.onAllowBluetooth, modifier = Modifier.heightIn(min = BUTTON_MIN_HEIGHT)) {
            Text(text = stringResource(R.string.cgm_direct_allow), style = typography.label)
        }
    }
}

@Composable
private fun errorLine(error: DirectCgmError, actions: DirectCgmActions) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(text = errorText(error), style = typography.body, color = colors.warning)
        if (error == DirectCgmError.Oop2NotInstalled) {
            TextButton(onClick = actions.onOpenOop2Help, modifier = Modifier.heightIn(min = BUTTON_MIN_HEIGHT)) {
                Text(text = stringResource(R.string.cgm_direct_oop2_help), style = typography.label)
            }
        }
    }
}

@Composable
private fun scanProgressLine(scan: ScanProgress) {
    val text = when (scan) {
        ScanProgress.Idle -> return
        ScanProgress.HoldPhone -> R.string.cgm_direct_hold_phone
        ScanProgress.Reading -> R.string.cgm_direct_reading
    }
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(text),
        style = typography.body,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun sensorCard(sensor: SensorCardModel) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm") }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(DdiaryDimensions.space3),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
    ) {
        Text(
            text = stringResource(R.string.cgm_direct_card_title, sensor.serial),
            style = typography.title,
            color = colors.glucoseValue,
        )
        statusPill(sensor.pill)
        if (sensor.pill is SensorPill.NoPackets) {
            Text(
                text = stringResource(R.string.cgm_direct_fill_hint),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
        if (sensor.pill != SensorPill.Ended) {
            Text(
                text = stringResource(
                    R.string.cgm_direct_running,
                    durationText(sensor.runningMinutes),
                    durationText(sensor.timeLeftMinutes),
                ),
                style = typography.body,
                color = colors.glucoseValue,
            )
        }
        sensor.lastScan?.let { scan ->
            Text(
                text = stringResource(
                    R.string.cgm_direct_last_scan,
                    timeFormat.format(scan.localTime),
                    scan.historyPoints,
                ),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
        Text(
            text = stringResource(R.string.cgm_direct_scale_factory),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

/** A coloured dot plus the words: the pill never relies on colour alone (UI spec 0010 section 7). */
@Composable
private fun statusPill(pill: SensorPill) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val dot = when (pill) {
        is SensorPill.Streaming -> Color(STREAMING_DOT_ARGB)
        is SensorPill.WarmUp, is SensorPill.NoPackets -> colors.warning
        SensorPill.Ended -> colors.glucoseUnit
    }
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Box(modifier = Modifier.size(DOT_SIZE).clip(CircleShape).background(dot))
        Text(text = pillText(pill), style = typography.body, color = colors.glucoseValue)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun directCgmButtons(sensor: SensorCardModel?, actions: DirectCgmActions) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val modifier = Modifier.heightIn(min = BUTTON_MIN_HEIGHT)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Button(onClick = actions.onScanAgain, modifier = modifier) {
            Text(text = stringResource(R.string.cgm_direct_scan_again), style = typography.label)
        }
        if (sensor?.pill == SensorPill.Ended) {
            Button(onClick = actions.onNewSensor, modifier = modifier) {
                Text(text = stringResource(R.string.cgm_direct_new_sensor), style = typography.label)
            }
        }
        if (sensor != null) {
            OutlinedButton(onClick = actions.onReleaseClick, modifier = modifier) {
                Text(text = stringResource(R.string.cgm_direct_release), style = typography.label)
            }
        }
    }
}
