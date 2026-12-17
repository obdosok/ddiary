package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ddiary.ui.R
import com.ddiary.ui.component.outOfRangeMarker
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val NON_BREAKING_SPACE = "\u00A0"
private const val TREND_ARROW_CAP_RATIO = 0.7f
private val POPUP_ELEVATION = 4.dp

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
                headerValueRow(reading, slots.trailing, slots.meta)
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
    headerMeta: (@Composable () -> Unit)?,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val showStale = reading.freshness == HomeHeaderFreshness.STALE
    val muted = reading.freshness != HomeHeaderFreshness.FRESH
    val valueText = if (reading.freshness == HomeHeaderFreshness.NO_DATA) NO_VALUE else reading.valueText
    val trend = reading.sourceTrend.takeIf { reading.freshness != HomeHeaderFreshness.NO_DATA }
    val age = ageText(reading.age)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = valueText,
                style = typography.valueHero,
                color = if (muted) colors.glucoseUnit else colors.glucoseValue,
                maxLines = 1,
            )
            if (trend != null) sourceTrend(trend, colors, typography)
            trailing?.invoke()
        }
        Text(
            text = if (showStale) stringResource(R.string.header_stale_age, age) else age,
            style = if (showStale) {
                typography.meta.copy(fontWeight = FontWeight.SemiBold)
            } else {
                typography.meta
            },
            color = if (showStale) colors.glucoseValue else colors.glucoseUnit,
            textAlign = TextAlign.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = DdiaryDimensions.space1),
        )
        headerInfoButton(reading, headerMeta)
    }
}

@Composable
private fun sourceTrend(
    trend: HeaderSourceTrend,
    colors: DdiaryColors,
    typography: DdiaryTypography,
) {
    val arrowSize = typography.valueHero.fontSize * TREND_ARROW_CAP_RATIO
    Text(
        text = trend.arrowText,
        style = typography.title.copy(fontSize = arrowSize, lineHeight = arrowSize),
        color = colors.glucoseValue,
        modifier = Modifier.padding(start = DdiaryDimensions.space2),
    )
    Text(
        text = trend.deltaText.substringBefore(NON_BREAKING_SPACE),
        style = typography.meta,
        color = colors.glucoseUnit,
        modifier = Modifier.padding(start = DdiaryDimensions.space1),
    )
}

@Composable
private fun headerInfoButton(
    reading: HomeHeaderReading,
    headerMeta: (@Composable () -> Unit)?,
) {
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { infoOpen = !infoOpen },
            modifier = Modifier.size(DdiaryDimensions.minTouchTarget),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_info),
                contentDescription = stringResource(R.string.header_info),
            )
        }
        if (infoOpen) {
            val offsetY = with(LocalDensity.current) {
                DdiaryDimensions.minTouchTarget.roundToPx()
            }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, offsetY),
                onDismissRequest = { infoOpen = false },
                properties = PopupProperties(focusable = true),
            ) {
                headerInfoContent(reading, headerMeta)
            }
        }
    }
}

@Composable
private fun headerInfoContent(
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
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = POPUP_ELEVATION,
    ) {
        Column(
            modifier = Modifier.padding(DdiaryDimensions.space3),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Text(text = reading.unitText, style = typography.meta, color = colors.glucoseUnit)
            Text(text = sourceAgeText, style = typography.meta, color = colors.glucoseUnit)
            if (showTrend) {
                Text(
                    text = stringResource(R.string.header_trend_from_source),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
            headerMeta?.invoke()
        }
    }
}
