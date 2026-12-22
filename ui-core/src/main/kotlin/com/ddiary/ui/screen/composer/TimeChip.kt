package com.ddiary.ui.screen.composer

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Test tag of the group holding the offset buttons. */
internal const val TIME_OFFSETS_TAG = "time_offsets"
private val OFFSET_CHIP_PADDING = 8.dp
private const val MINUS_SIGN = "\u2212"
private const val PLUS_SIGN = "+"
private const val CARET = "\u25BE"
private const val DATE_TIME_SEPARATOR = ", "
private const val HALF_HOUR_MINUTES = 30
private const val TEN_MINUTES = 10
private val EDITOR_EARLIER_MINUTES = listOf(HALF_HOUR_MINUTES, TEN_MINUTES)
private val EDITOR_LATER_MINUTES = listOf(TEN_MINUTES, HALF_HOUR_MINUTES)

/**
 * Time chip of a new record and of the editor: "Now" or the selected time, offset chips, the
 * editor's ±10/±30 chips, and the clamp message (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun timeChip(state: TimeChipState, enabled: Boolean, controller: TimeChipController) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            timeChipSlot(state, enabled, controller, typography)
            Row(
                modifier = Modifier.testTag(TIME_OFFSETS_TAG),
                verticalAlignment = Alignment.CenterVertically,
            ) { offsetButtons(enabled, controller, typography) }
        }
        if (state.futureClamped) clampMessage(typography)
    }
}

/** The offset buttons (and "Now" of a new record) form one group, so the flow wraps it as a whole. */
@Composable
private fun offsetButtons(
    enabled: Boolean,
    controller: TimeChipController,
    typography: DdiaryTypography,
) {
    EDITOR_EARLIER_MINUTES.forEach { minutes ->
        offsetChip(
            label = MINUS_SIGN + minutes,
            description = pluralStringResource(R.plurals.composer_time_earlier_content_description, minutes, minutes),
            enabled = enabled,
            typography = typography,
            onClick = { controller.onEarlierClicked(minutes) },
        )
    }
    EDITOR_LATER_MINUTES.forEach { minutes ->
        offsetChip(
            label = PLUS_SIGN + minutes,
            description = pluralStringResource(R.plurals.composer_time_later_content_description, minutes, minutes),
            enabled = enabled,
            typography = typography,
            onClick = { controller.onLaterClicked(minutes) },
        )
    }
}

@Composable
private fun clampMessage(typography: DdiaryTypography) {
    Text(
        text = stringResource(R.string.composer_time_future_clamped),
        style = typography.meta,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun chipCaret(typography: DdiaryTypography) {
    Text(
        text = CARET,
        style = typography.label,
        modifier = Modifier.clearAndSetSemantics {},
    )
}

/** A quiet offset button: text only, in the primary colour (UI spec 0003 section 2a). */
@Composable
private fun offsetChip(
    label: String,
    description: String,
    enabled: Boolean,
    typography: DdiaryTypography,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = OFFSET_CHIP_PADDING),
        modifier = Modifier
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .widthIn(min = DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = description },
    ) {
        Text(text = label, style = typography.label)
    }
}

@Composable
internal fun chipLabel(state: TimeChipState): String {
    val locale = LocalConfiguration.current.locales[0]
    val selected = state.selected.localDateTime()
    val today = selected.toLocalDate() == state.anchor.localDateTime().toLocalDate()
    return when {
        !state.editing && !state.changed -> stringResource(R.string.composer_time_now)
        state.editing && today -> stringResource(R.string.composer_time_today, localizedTime(locale, selected))
        state.editing -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).format(selected)
        today -> localizedTime(locale, selected)
        else -> shortDate(locale, selected) + DATE_TIME_SEPARATOR + localizedTime(locale, selected)
    }
}

/** Day and month in the locale's order, without the year. */
private fun shortDate(locale: Locale, localDateTime: LocalDateTime): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale).format(localDateTime)

internal fun localizedTime(locale: Locale, localDateTime: LocalDateTime): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(localDateTime)
