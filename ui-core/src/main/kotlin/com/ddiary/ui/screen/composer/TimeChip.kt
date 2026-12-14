package com.ddiary.ui.screen.composer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val MINUS_SIGN = "\u2212"
private const val CARET = "\u25BE"
private const val MINUTES_PER_HOUR = 60
private const val HALF_HOUR_MINUTES = 30
private const val TEN_MINUTES = 10
private val EARLIER_OFFSETS_MINUTES = listOf(MINUTES_PER_HOUR, HALF_HOUR_MINUTES, TEN_MINUTES)

/**
 * Time chip of a new record: "Now" until changed, cumulative earlier offsets, and the clamp message
 * (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
@Composable
internal fun timeChip(
    state: TimeChipState,
    enabled: Boolean,
    onNowClicked: () -> Unit,
    onEarlierClicked: (Int) -> Unit,
    onChipClicked: () -> Unit,
) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            AssistChip(
                onClick = onChipClicked,
                enabled = enabled,
                modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                label = { Text(text = chipLabel(state), style = typography.label) },
                trailingIcon = {
                    Text(
                        text = CARET,
                        style = typography.label,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                },
            )
            EARLIER_OFFSETS_MINUTES.forEach { minutes ->
                earlierChip(
                    minutes = minutes,
                    enabled = enabled,
                    typography = typography,
                    onEarlierClicked = onEarlierClicked,
                )
            }
            if (state.changed) {
                AssistChip(
                    onClick = onNowClicked,
                    enabled = enabled,
                    modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    label = { Text(text = stringResource(R.string.composer_time_now), style = typography.label) },
                )
            }
        }
        if (state.futureClamped) {
            Text(
                text = stringResource(R.string.composer_time_future_clamped),
                style = typography.meta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun earlierChip(
    minutes: Int,
    enabled: Boolean,
    typography: DdiaryTypography,
    onEarlierClicked: (Int) -> Unit,
) {
    val description = pluralStringResource(R.plurals.composer_time_earlier_content_description, minutes, minutes)
    AssistChip(
        onClick = { onEarlierClicked(minutes) },
        enabled = enabled,
        modifier = Modifier
            .heightIn(min = DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = description },
        label = { Text(text = MINUS_SIGN + minutes.toString(), style = typography.label) },
    )
}

@Composable
private fun chipLabel(state: TimeChipState): String {
    val locale = LocalConfiguration.current.locales[0]
    val selected = state.selected.localDateTime()
    return when {
        !state.changed -> stringResource(R.string.composer_time_now)
        selected.toLocalDate() == state.anchor.localDateTime().toLocalDate() ->
            stringResource(R.string.composer_time_today, localizedTime(locale, selected))

        else -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale).format(selected)
    }
}

private fun localizedTime(locale: Locale, localDateTime: LocalDateTime): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(localDateTime)
