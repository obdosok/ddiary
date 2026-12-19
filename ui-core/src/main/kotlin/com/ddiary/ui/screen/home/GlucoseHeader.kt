package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ddiary.ui.R
import com.ddiary.ui.component.outOfRangeMarker
import com.ddiary.ui.extension.LocalHeaderSourceLabel
import com.ddiary.ui.extension.LocalHeaderSourceLink
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val NON_BREAKING_SPACE = "\u00A0"
private const val LATE_AGE_MINUTES = 5
private const val TREND_ARROW_CAP_RATIO = 0.7f
private val POPUP_ELEVATION = 4.dp

/**
 * Reading header card of UI spec 0006 section 2, centred on the value: fresh, stale with a waiting
 * card, no data with a sync-result card, and no reading yet.
 */
@Composable
internal fun glucoseHeader(
    reading: HomeHeaderReading?,
    showNoReading: Boolean,
    onRefresh: (() -> Unit)? = null,
    onOpenSources: (() -> Unit)? = null,
    slots: HeaderSlots = HeaderSlots(),
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HomeCardGap),
    ) {
        if (reading == null) {
            noReadingCard(showNoReading)
        } else {
            readingCard(reading, slots)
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
private fun noReadingCard(showNoReading: Boolean) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    homeCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(HomeCardPadding)
                .semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
        ) {
            Text(text = NO_VALUE, style = typography.valueHero, color = colors.glucoseValue)
            if (showNoReading) {
                Text(
                    text = stringResource(R.string.home_header_no_reading),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                )
            }
        }
    }
}

@Composable
private fun readingCard(reading: HomeHeaderReading, slots: HeaderSlots) {
    val description = headerContentDescription(reading)
    homeCard(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(HomeCardPadding)
                    .semantics(mergeDescendants = true) { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space1),
            ) {
                headerValueRow(reading, slots.trailing)
                headerLine(reading, slots.delta)
                if (reading.isOutOfRange) {
                    outOfRangeMarker()
                }
            }
            headerInfoButton(reading, slots, Modifier.align(Alignment.TopEnd))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun headerValueRow(
    reading: HomeHeaderReading,
    trailing: (@Composable () -> Unit)?,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val muted = reading.freshness != HomeHeaderFreshness.FRESH
    val valueText = if (reading.freshness == HomeHeaderFreshness.NO_DATA) NO_VALUE else reading.valueText
    val trend = reading.sourceTrend.takeIf { reading.freshness != HomeHeaderFreshness.NO_DATA }
    FlowRow(
        modifier = Modifier.padding(horizontal = DdiaryDimensions.minTouchTarget - DdiaryDimensions.space3),
        horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = valueText,
            style = typography.valueHero,
            color = if (muted) colors.glucoseUnit else colors.glucoseValue,
            maxLines = 1,
        )
        if (trend != null) sourceTrendArrow(trend, colors, typography)
        trailing?.invoke()
    }
}

/** The one small line under the value: delta, then the age from 5 minutes or "stale · 22 min". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun headerLine(
    reading: HomeHeaderReading,
    delta: (@Composable () -> Unit)?,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val age = ageText(reading.age)
    val sourceDelta = reading.sourceTrend?.takeIf { reading.freshness != HomeHeaderFreshness.NO_DATA }
    val ageLine = when {
        reading.freshness == HomeHeaderFreshness.STALE -> stringResource(R.string.header_stale_age, age)
        reading.freshness == HomeHeaderFreshness.NO_DATA -> null
        reading.age.isLate() -> stringResource(R.string.header_late_age, age)
        else -> null
    }
    if (sourceDelta == null && delta == null && ageLine == null) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (sourceDelta != null) {
            Text(
                text = stringResource(
                    R.string.header_delta,
                    sourceDelta.deltaText.substringBefore(NON_BREAKING_SPACE),
                ),
                style = typography.meta,
                color = colors.glucoseUnit,
            )
        }
        delta?.invoke()
        if (ageLine != null) {
            val stale = reading.freshness == HomeHeaderFreshness.STALE
            Text(
                text = ageLine,
                style = if (stale) typography.meta.copy(fontWeight = FontWeight.SemiBold) else typography.meta,
                color = if (stale) colors.warning else colors.glucoseUnit,
            )
        }
    }
}

private fun HomeAge.isLate(): Boolean = this !is HomeAge.Minutes || minutes >= LATE_AGE_MINUTES

@Composable
private fun sourceTrendArrow(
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
}

@Composable
private fun headerInfoButton(
    reading: HomeHeaderReading,
    slots: HeaderSlots,
    modifier: Modifier = Modifier,
) {
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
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
                headerInfoContent(reading, slots.meta, onLinkClick = { infoOpen = false })
            }
        }
    }
}

@Composable
private fun headerInfoContent(
    reading: HomeHeaderReading,
    headerMeta: (@Composable () -> Unit)?,
    onLinkClick: () -> Unit,
) {
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val age = ageText(reading.age)
    val sourceAgeText = when (reading.source) {
        HomeHeaderSource.COMPANION -> stringResource(R.string.header_source_companion, age)
        HomeHeaderSource.FINGERSTICK -> stringResource(R.string.home_header_source_fingerstick, age)
        HomeHeaderSource.OTHER ->
            reading.sourceId?.let { LocalHeaderSourceLabel.current?.invoke(it, age) }
                ?: stringResource(R.string.home_tile_age_ago, age)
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
            reading.sourceId?.takeIf { reading.source == HomeHeaderSource.OTHER }
                ?.let { LocalHeaderSourceLink.current?.invoke(it) }
                ?.let { link ->
                    TextButton(
                        onClick = {
                            onLinkClick()
                            link.onClick()
                        },
                        modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
                    ) {
                        Text(text = link.label, style = typography.label)
                    }
                }
            headerMeta?.invoke()
        }
    }
}
