package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.component.outOfRangeMarker
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * Reading header with the source and age states of UI spec 0006 section 2: fresh, stale with a
 * waiting card, no data with a sync-result card, and no reading yet.
 */
@Composable
internal fun glucoseHeader(
    reading: HomeHeaderReading?,
    showNoReading: Boolean,
    onRefresh: (() -> Unit)? = null,
    onOpenSources: (() -> Unit)? = null,
    slots: HeaderSlots = HeaderSlots(),
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2),
    ) {
        if (reading == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                Text(
                    text = NO_VALUE,
                    style = typography.valueHero,
                    color = colors.glucoseValue,
                )
                if (showNoReading) {
                    Text(
                        text = stringResource(R.string.home_header_no_reading),
                        style = typography.meta,
                        color = colors.glucoseUnit,
                    )
                }
            }
        } else {
            val description = headerContentDescription(reading)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) { contentDescription = description },
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                headerValueRow(reading, slots.trailing)
                headerMetaRow(reading, slots.meta)
                if (reading.isOutOfRange) {
                    outOfRangeMarker()
                }
            }
            if (reading.freshness != HomeHeaderFreshness.FRESH) {
                headerCard(
                    reading = reading,
                    onRefresh = onRefresh,
                    onOpenSources = onOpenSources,
                )
            }
        }
    }
}

@Composable
private fun headerValueRow(
    reading: HomeHeaderReading,
    trailing: (@Composable () -> Unit)?,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val showStale = reading.freshness == HomeHeaderFreshness.STALE
    val muted = reading.freshness != HomeHeaderFreshness.FRESH
    val valueText = if (reading.freshness == HomeHeaderFreshness.NO_DATA) NO_VALUE else reading.valueText
    val trend = reading.sourceTrend.takeIf { reading.freshness != HomeHeaderFreshness.NO_DATA }
    Row {
        Text(
            text = valueText,
            style = typography.valueHero,
            color = if (muted) colors.glucoseUnit else colors.glucoseValue,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = reading.unitText,
            style = typography.meta,
            color = colors.glucoseUnit,
            modifier = Modifier
                .alignByBaseline()
                .padding(start = DdiaryDimensions.space1),
        )
        if (trend != null) {
            Text(
                text = trend.arrowText,
                style = typography.title,
                color = colors.glucoseValue,
                modifier = Modifier
                    .alignByBaseline()
                    .padding(start = DdiaryDimensions.space2),
            )
            Text(
                text = trend.deltaText,
                style = typography.meta,
                color = colors.glucoseUnit,
                modifier = Modifier
                    .alignByBaseline()
                    .padding(start = DdiaryDimensions.space1),
            )
        }
        if (showStale) {
            Text(
                text = stringResource(R.string.header_stale),
                style = typography.meta,
                color = colors.glucoseUnit,
                modifier = Modifier
                    .alignByBaseline()
                    .padding(start = DdiaryDimensions.space1),
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun headerMetaRow(
    reading: HomeHeaderReading,
    headerMeta: (@Composable () -> Unit)?,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val age = ageText(reading.age)
    val sourceAgeText = when (reading.source) {
        HomeHeaderSource.COMPANION -> stringResource(R.string.header_source_companion, age)
        HomeHeaderSource.FINGERSTICK -> stringResource(R.string.home_header_source_fingerstick, age)
        HomeHeaderSource.OTHER -> stringResource(R.string.home_tile_age_ago, age)
    }
    val showTrend = reading.sourceTrend != null && reading.freshness != HomeHeaderFreshness.NO_DATA
    Row {
        Text(text = sourceAgeText, style = typography.meta, color = colors.glucoseUnit)
        if (showTrend) {
            Text(
                text = stringResource(R.string.history_row_subtitle_separator),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
            Text(
                text = stringResource(R.string.header_trend_from_source),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
        headerMeta?.invoke()
    }
}
