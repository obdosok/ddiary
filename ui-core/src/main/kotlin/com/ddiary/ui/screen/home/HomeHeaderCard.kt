package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

@Composable
internal fun headerCard(
    reading: HomeHeaderReading,
    onRefresh: (() -> Unit)?,
    onOpenSources: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val title = headerCardTitle(reading) ?: return
    val secondLine = headerCardSecondLine(reading)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space3),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                Text(text = title, style = typography.body, color = colors.glucoseValue)
                if (secondLine != null) {
                    Text(text = secondLine, style = typography.meta, color = colors.glucoseUnit)
                }
            }
            if (onRefresh != null || onOpenSources != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2)) {
                    if (onRefresh != null) {
                        Button(
                            onClick = onRefresh,
                            modifier = Modifier
                                .heightIn(min = DdiaryDimensions.minTouchTarget)
                                .widthIn(min = DdiaryDimensions.minTouchTarget),
                        ) {
                            Text(text = stringResource(R.string.common_refresh), style = typography.label)
                        }
                    }
                    if (onOpenSources != null) {
                        OutlinedButton(
                            onClick = onOpenSources,
                            modifier = Modifier
                                .heightIn(min = DdiaryDimensions.minTouchTarget)
                                .widthIn(min = DdiaryDimensions.minTouchTarget),
                        ) {
                            Text(text = stringResource(R.string.header_sources), style = typography.label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun headerCardTitle(reading: HomeHeaderReading): String? = when (reading.freshness) {
    HomeHeaderFreshness.STALE -> stringResource(R.string.header_stale_card, ageText(reading.age))
    HomeHeaderFreshness.NO_DATA -> stringResource(R.string.header_no_data_card, ageText(reading.age))
    HomeHeaderFreshness.FRESH -> null
}

@Composable
private fun headerCardSecondLine(reading: HomeHeaderReading): String? = when (reading.freshness) {
    HomeHeaderFreshness.STALE -> stringResource(R.string.header_stale_waiting)
    HomeHeaderFreshness.NO_DATA -> when (reading.syncResult) {
        HeaderSyncResult.NOT_RESPONDING -> stringResource(R.string.header_companion_not_responding)
        HeaderSyncResult.NO_NEW_READINGS -> stringResource(R.string.header_no_new_readings)
        null -> null
    }
    HomeHeaderFreshness.FRESH -> null
}
