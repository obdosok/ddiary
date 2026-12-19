package com.ddiary.ui.full.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.ddiary.ui.theme.DdiaryTheme

internal const val LIGHT_RANGE_LOW_ARGB = 0xFFEC4647
internal const val DARK_RANGE_LOW_ARGB = 0xFFE5484D
internal const val LIGHT_RANGE_HIGH_ARGB = 0xFFF2A600
internal const val DARK_RANGE_HIGH_ARGB = 0xFFC98E0A
private const val LIGHT_TARGET_BAND_ALPHA = 0.06f
private const val DARK_TARGET_BAND_ALPHA = 0.08f
private const val DARK_BACKGROUND_LUMINANCE_THRESHOLD = 0.5f

/** Level B range colours of the design system (design system 2.3; UI spec 0014). */
@Immutable
data class RangeColors(
    val low: Color,
    val high: Color,
    val inTarget: Color,
    val targetBand: Color,
) {
    companion object {
        fun light(onSurface: Color, dataGlucose: Color): RangeColors = RangeColors(
            low = Color(LIGHT_RANGE_LOW_ARGB),
            high = Color(LIGHT_RANGE_HIGH_ARGB),
            inTarget = dataGlucose,
            targetBand = onSurface.copy(alpha = LIGHT_TARGET_BAND_ALPHA),
        )

        fun dark(onSurface: Color, dataGlucose: Color): RangeColors = RangeColors(
            low = Color(DARK_RANGE_LOW_ARGB),
            high = Color(DARK_RANGE_HIGH_ARGB),
            inTarget = dataGlucose,
            targetBand = onSurface.copy(alpha = DARK_TARGET_BAND_ALPHA),
        )
    }
}

/** Range colours for the active light/dark scheme and theme tokens. */
@Composable
fun rememberRangeColors(): RangeColors {
    val dark = MaterialTheme.colorScheme.background.luminance() < DARK_BACKGROUND_LUMINANCE_THRESHOLD
    val onSurface = MaterialTheme.colorScheme.onSurface
    val dataGlucose = DdiaryTheme.dataColors.dataGlucose
    return remember(dark, onSurface, dataGlucose) {
        if (dark) RangeColors.dark(onSurface, dataGlucose) else RangeColors.light(onSurface, dataGlucose)
    }
}
