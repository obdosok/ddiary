package com.ddiary.ui.screen.pen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.domain.SourceId
import com.ddiary.ui.R
import com.ddiary.ui.screen.composer.SegmentedOptions
import com.ddiary.ui.screen.composer.segmentedControl
import com.ddiary.ui.screen.settings.injectionSiteLabel
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val ROWS_WITHOUT_SCROLL = 4

// Half a row shows under the last full one, as the sign that the list scrolls.
private const val VISIBLE_ROWS_OF_A_LONG_LIST = 4.5f

/** Result state; with no new doses it is the Nothing new state (UI spec 0009 section 2). */
@Composable
internal fun resultContent(state: PenSheetUiState.Result, controller: PenSheetController) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        if (state.doses.isEmpty()) nothingNew(state.insulinName) else savedDoses(state, controller)
    }
}

@Composable
private fun nothingNew(insulinName: String) {
    cardTitle(stringResource(R.string.nfc_pen_no_new))
    Text(
        text = stringResource(R.string.nfc_pen_no_new_subtitle, insulinName),
        style = DdiaryTypography.from(MaterialTheme.typography).body,
    )
}

@Composable
private fun ColumnScope.savedDoses(state: PenSheetUiState.Result, controller: PenSheetController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val siteText = state.site?.let { injectionSiteLabel(it) } 
        ?: stringResource(R.string.insulin_site_not_set).replaceFirstChar { it.lowercase() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        cardTitle(stringResource(R.string.nfc_pen_result_title))
    }
    Text(
        text = stringResource(R.string.nfc_pen_result_subtitle, state.insulinName, siteText),
        style = typography.body,
    )
    doseList(state, controller)
    if (state.actionFailed) {
        Text(
            text = stringResource(R.string.nfc_pen_change_failed),
            style = typography.meta,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    Button(
        onClick = controller::onDismiss,
        enabled = !state.isBusy,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.nfc_pen_done))
    }
}

@Composable
private fun ColumnScope.doseList(state: PenSheetUiState.Result, controller: PenSheetController) {
    val scroll = rememberScrollState()
    val isLong = state.doses.size + state.alreadyRows.size > ROWS_WITHOUT_SCROLL
    // A dose row is as tall as its switch and the space around it.
    val rowHeight = DdiaryDimensions.minTouchTarget + DdiaryDimensions.space3
    val longListHeight = rowHeight * VISIBLE_ROWS_OF_A_LONG_LIST
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .then(if (isLong) Modifier.heightIn(max = longListHeight) else Modifier)
            // A list that fits takes no drag, so that a swipe down over it closes the card.
            .verticalScroll(scroll, enabled = scroll.maxValue > 0),
    ) {
        state.doses.forEach { row ->
            key(row.recordId) { doseRow(row, enabled = !state.isBusy, onToggle = controller::onAirShotToggled) }
        }
        state.alreadyRows.forEach { row -> alreadyRow(row) }
    }
}

/** The switch sits beside the dose, and goes under it where the two do not fit whole. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun doseRow(row: PenDoseRow, enabled: Boolean, onToggle: (String) -> Unit) {
    val amount = stringResource(R.string.unit_insulin_value, row.doseText)
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .padding(vertical = DdiaryDimensions.space1),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1, Alignment.CenterVertically),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .padding(end = DdiaryDimensions.space2)
                .semantics(mergeDescendants = true) {},
        ) {
            // Both kinds are measured and one is seen: a switch must not move the control under the finger.
            listOf(false, true).forEach { airShot ->
                doseLabel(
                    amount = amount,
                    timeText = row.timeText,
                    isAirShot = airShot,
                    modifier = if (airShot == row.isAirShot) Modifier else Modifier.alpha(0f).clearAndSetSemantics {},
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .width(IntrinsicSize.Max),
        ) {
            kindSwitch(row, amount, enabled, onToggle)
        }
    }
}

@Composable
private fun doseLabel(amount: String, timeText: String, isAirShot: Boolean, modifier: Modifier) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = modifier) {
        Text(
            text = amount,
            style = if (isAirShot) typography.body else typography.valueTile,
            color = if (isAirShot) muted else MaterialTheme.colorScheme.onSurface,
        )
        // The air shot is told by text, not colour alone (UI spec 0009 section 7).
        Text(
            text = if (isAirShot) stringResource(R.string.nfc_pen_dose_air_shot, timeText) else timeText,
            style = typography.meta,
            color = muted,
        )
    }
}

@Composable
private fun kindSwitch(row: PenDoseRow, amount: String, enabled: Boolean, onToggle: (String) -> Unit) {
    val labels = listOf(
        stringResource(R.string.nfc_pen_kind_dose),
        stringResource(R.string.nfc_pen_kind_air_shot),
    )
    val selected = if (row.isAirShot) 1 else 0
    segmentedControl(
        labels = labels,
        selectedIndex = selected,
        // The selected part is already the record's kind, so a tap on it writes nothing.
        onSelected = { if (it != selected) onToggle(row.recordId) },
        isEnabled = { enabled },
        options = SegmentedOptions(
            descriptions = labels.map { stringResource(R.string.nfc_pen_row_action, it, amount, row.timeText) },
            boldSelected = true,
            narrowParts = true,
        ),
    )
}

@Composable
private fun alreadyRow(row: PenAlreadyRow) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = DdiaryDimensions.listRowMinHeight)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "${row.timeText} · ${stringResource(R.string.unit_insulin_value, row.doseText)}",
            style = typography.body,
        )
        Text(
            text = stringResource(R.string.nfc_pen_dose_already, sourceLabel(row.source)),
            style = typography.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The History source names where they exist, else "entered manually" or "another source" (UI spec 0009 section 6). */
@Composable
private fun sourceLabel(source: SourceId): String = when (source) {
    SourceId.NFC_PEN -> stringResource(R.string.history_source_nfc)
    SourceId.LOCAL_COMPANION -> stringResource(R.string.history_source_companion)
    SourceId.MANUAL -> stringResource(R.string.nfc_pen_source_manual)
    else -> stringResource(R.string.nfc_pen_source_other)
}
