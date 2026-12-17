package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.TrendArrow
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private const val MINUS_SIGN = "\u2212"
private const val PLUS_SIGN = "+"

/**
 * App-computed arrow and delta for the header trailing slot (UI spec 0014 sections 2 and 7);
 * hidden while the trend is `null`, descriptive only.
 */
@Composable
fun appTrend(
    trend: GlucoseTrend?,
    deltaText: String,
    modifier: Modifier = Modifier,
) {
    if (trend == null) return
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val description = appTrendDescription(trend, deltaText)
    Row(
        modifier = modifier
            .padding(start = DdiaryDimensions.space2)
            .semantics { contentDescription = description },
    ) {
        Text(
            text = arrowGlyph(trend.arrow),
            style = typography.title,
            color = colors.glucoseValue,
        )
        Text(
            text = deltaText,
            style = typography.meta,
            color = colors.glucoseUnit,
            modifier = Modifier.padding(start = DdiaryDimensions.space1),
        )
    }
}

/**
 * Meta-line note that the trend is computed by the app (UI spec 0014 sections 2 and 7);
 * hidden while the trend is `null`.
 */
@Composable
fun appTrendMeta(trend: GlucoseTrend?, modifier: Modifier = Modifier) {
    if (trend == null) return
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Row(modifier = modifier) {
        Text(
            text = stringResource(R.string.full_trend_separator),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
        Text(
            text = stringResource(R.string.full_trend_app),
            style = typography.meta,
            color = colors.glucoseUnit,
        )
    }
}

@Composable
private fun appTrendDescription(trend: GlucoseTrend, deltaText: String): String {
    val word = stringResource(trendWordRes(trend.arrow))
    val visibleNumber = deltaText.takeWhile { !it.isWhitespace() }
    val magnitude = visibleNumber.removePrefix(PLUS_SIGN).removePrefix(MINUS_SIGN)
    val signedDelta = when {
        visibleNumber.startsWith(PLUS_SIGN) -> stringResource(R.string.full_trend_plus, magnitude)
        visibleNumber.startsWith(MINUS_SIGN) -> stringResource(R.string.full_trend_minus, magnitude)
        else -> magnitude
    }
    val delta = stringResource(R.string.full_trend_delta_description, signedDelta)
    return stringResource(R.string.full_trend_content_description, word, delta)
}

private fun trendWordRes(arrow: TrendArrow): Int = when (arrow) {
    TrendArrow.FLAT -> R.string.full_trend_flat
    TrendArrow.RISING -> R.string.full_trend_rising
    TrendArrow.FALLING -> R.string.full_trend_falling
    TrendArrow.RISING_FAST -> R.string.full_trend_rising_fast
    TrendArrow.FALLING_FAST -> R.string.full_trend_falling_fast
    TrendArrow.RISING_VERY_FAST -> R.string.full_trend_rising_very_fast
    TrendArrow.FALLING_VERY_FAST -> R.string.full_trend_falling_very_fast
}

private fun arrowGlyph(arrow: TrendArrow): String = when (arrow) {
    TrendArrow.FLAT -> "\u2192"
    TrendArrow.RISING -> "\u2197"
    TrendArrow.FALLING -> "\u2198"
    TrendArrow.RISING_FAST -> "\u2191"
    TrendArrow.FALLING_FAST -> "\u2193"
    TrendArrow.RISING_VERY_FAST -> "\u2191\u2191"
    TrendArrow.FALLING_VERY_FAST -> "\u2193\u2193"
}
