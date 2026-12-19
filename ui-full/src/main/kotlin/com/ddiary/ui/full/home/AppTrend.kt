package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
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

private const val NON_BREAKING_SPACE = "\u00A0"
private const val TREND_ARROW_CAP_RATIO = 0.7f

/**
 * App-computed arrow for the header trailing slot (UI spec 0014 sections 2 and 7); the spoken
 * label still carries the delta. Hidden while the trend is `null`, descriptive only.
 */
@Composable
fun appTrend(
    trend: GlucoseTrend?,
    deltaText: String,
    deltaMagnitudeText: String,
    modifier: Modifier = Modifier,
) {
    if (trend == null) return
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val description = appTrendDescription(trend, deltaText, deltaMagnitudeText)
    val arrowSize = typography.valueHero.fontSize * TREND_ARROW_CAP_RATIO
    Row(
        modifier = modifier
            .padding(start = DdiaryDimensions.space2)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = arrowGlyph(trend.arrow),
            style = typography.title.copy(fontSize = arrowSize, lineHeight = arrowSize),
            color = colors.glucoseValue,
        )
    }
}

/**
 * App-computed unitless delta ("+4 in 5 min") for the line under the header value; hidden while
 * the trend is `null`.
 */
@Composable
fun appTrendDelta(trend: GlucoseTrend?, deltaText: String, modifier: Modifier = Modifier) {
    if (trend == null) return
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(com.ddiary.ui.R.string.header_delta, deltaText),
        style = typography.meta,
        color = colors.glucoseUnit,
        modifier = modifier,
    )
}

/**
 * Info-popup line noting that the trend is computed by the app (UI spec 0014 sections 2 and 7);
 * hidden while the trend is `null`.
 */
@Composable
fun appTrendMeta(trend: GlucoseTrend?, modifier: Modifier = Modifier) {
    if (trend == null) return
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Text(
        text = stringResource(R.string.full_trend_app),
        style = typography.meta,
        color = colors.glucoseUnit,
        modifier = modifier,
    )
}

@Composable
private fun appTrendDescription(
    trend: GlucoseTrend,
    deltaText: String,
    deltaMagnitudeText: String,
): String {
    val word = stringResource(trendWordRes(trend.arrow))
    val signedDeltaText = deltaText.substringBefore(NON_BREAKING_SPACE)
    val magnitude = deltaMagnitudeText.removePrefix("+")
    val sign = spokenSign(signedDeltaText, deltaMagnitudeText, trend.delta5MgDl)
    val signedDelta = when (sign) {
        SpokenSign.PLUS -> stringResource(R.string.full_trend_plus, magnitude)
        SpokenSign.MINUS -> stringResource(R.string.full_trend_minus, magnitude)
        SpokenSign.NONE -> magnitude
    }
    val delta = stringResource(R.string.full_trend_delta_description, signedDelta)
    return stringResource(
        R.string.full_trend_content_description,
        word,
        delta,
        stringResource(R.string.full_trend_app_spoken),
    )
}

internal enum class SpokenSign { PLUS, MINUS, NONE }

internal fun spokenSign(
    signedDeltaText: String,
    deltaMagnitudeText: String,
    deltaMgDl: Double,
): SpokenSign {
    // The formatter gives a positive magnitude a leading '+'; the spoken magnitude is unsigned.
    val magnitude = deltaMagnitudeText.removePrefix("+")
    return when {
        signedDeltaText != magnitude && deltaMgDl > 0.0 -> SpokenSign.PLUS
        signedDeltaText != magnitude && deltaMgDl < 0.0 -> SpokenSign.MINUS
        else -> SpokenSign.NONE
    }
}

internal fun trendWordRes(arrow: TrendArrow): Int = when (arrow) {
    TrendArrow.FLAT -> R.string.full_trend_flat
    TrendArrow.RISING -> R.string.full_trend_rising
    TrendArrow.FALLING -> R.string.full_trend_falling
    TrendArrow.RISING_FAST -> R.string.full_trend_rising_fast
    TrendArrow.FALLING_FAST -> R.string.full_trend_falling_fast
    TrendArrow.RISING_VERY_FAST -> R.string.full_trend_rising_very_fast
    TrendArrow.FALLING_VERY_FAST -> R.string.full_trend_falling_very_fast
}

internal fun arrowGlyph(arrow: TrendArrow): String = when (arrow) {
    TrendArrow.FLAT -> "\u2192"
    TrendArrow.RISING -> "\u2197"
    TrendArrow.FALLING -> "\u2198"
    TrendArrow.RISING_FAST -> "\u2191"
    TrendArrow.FALLING_FAST -> "\u2193"
    TrendArrow.RISING_VERY_FAST -> "\u2191\u2191"
    TrendArrow.FALLING_VERY_FAST -> "\u2193\u2193"
}
