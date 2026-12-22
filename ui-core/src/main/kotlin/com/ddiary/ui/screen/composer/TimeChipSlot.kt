package com.ddiary.ui.screen.composer

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.LocalDate
import java.time.LocalTime

private val CHIP_START = 12.dp
private val CHIP_END = 4.dp
private val CHIP_BORDER = 1.dp
private val EDITOR_CARET_SLOT = 24.dp
private val RESET_ICON_SIZE = 20.dp
private val WIDEST_TIME = LocalDate.EPOCH.atTime(LocalTime.MAX)

/**
 * The time chip in a slot as wide as its widest text of the day, so a change of the time never moves the offset
 * buttons (UI spec 0013 section 2, T10.86). A changed time of a new record trades the caret for the reset icon.
 */
@Composable
internal fun timeChipSlot(
    state: TimeChipState,
    enabled: Boolean,
    controller: TimeChipController,
    typography: DdiaryTypography,
) {
    val resettable = !state.editing && state.changed
    Box(propagateMinConstraints = true) {
        // Invisible and silent: only its width counts.
        Box(modifier = Modifier.alpha(0f).clearAndSetSemantics {}) { widestChip(state.editing, typography) }
        if (resettable) {
            resettableChip(chipLabel(state), enabled, controller, typography)
        } else {
            AssistChip(
                onClick = controller::onTimeChipClicked,
                enabled = enabled,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = chipLabel(state), style = typography.label) },
                trailingIcon = { chipCaret(typography) },
            )
        }
    }
}

/** The layout of [resettableChip] (and, wider than it, of the editor's chip) with the longest time of a day. */
@Composable
private fun widestChip(editing: Boolean, typography: DdiaryTypography) {
    val locale = LocalConfiguration.current.locales[0]
    val time = localizedTime(locale, WIDEST_TIME)
    val label = if (editing) stringResource(R.string.composer_time_today, time) else time
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = typography.label, modifier = Modifier.padding(start = CHIP_START, end = CHIP_END))
        Box(modifier = Modifier.size(if (editing) EDITOR_CARET_SLOT else DdiaryDimensions.minTouchTarget))
    }
}

/** The label opens the pickers; the reset icon is its own target and sets the time back to now. */
@Composable
private fun resettableChip(
    label: String,
    enabled: Boolean,
    controller: TimeChipController,
    typography: DdiaryTypography,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val reset = stringResource(R.string.composer_time_reset)
    Row(
        modifier = Modifier
            .height(DdiaryDimensions.minTouchTarget)
            .border(CHIP_BORDER, scheme.outlineVariant, shape)
            .clip(shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxHeight()
                .clickable(enabled = enabled, role = Role.Button, onClick = controller::onTimeChipClicked)
                .padding(start = CHIP_START, end = CHIP_END),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = label, style = typography.label)
        }
        Box(
            modifier = Modifier
                .size(DdiaryDimensions.minTouchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClick = controller::onNowClicked),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_time_reset),
                contentDescription = reset,
                tint = scheme.primary,
                modifier = Modifier.size(RESET_ICON_SIZE),
            )
        }
    }
}
