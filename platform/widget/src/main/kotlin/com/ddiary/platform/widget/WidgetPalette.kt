package com.ddiary.platform.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.color.ColorProvider

private const val TEXT_DAY = 0xFF1B1B1FL
private const val TEXT_NIGHT = 0xFFE3E2E6L
private const val MUTED_DAY = 0xFF74777FL
private const val MUTED_NIGHT = 0xFF8E9099L
private const val WARNING_DAY = 0xFFB26A00L
private const val WARNING_NIGHT = 0xFFFFB74DL
private const val BACKGROUND_DAY = 0xFFFDFBFFL
private const val BACKGROUND_NIGHT = 0xFF1B1B1FL
private const val BAND_ARGB = 0x334CAF50

internal val WIDGET_TEXT = ColorProvider(Color(TEXT_DAY), Color(TEXT_NIGHT))
internal val WIDGET_MUTED = ColorProvider(Color(MUTED_DAY), Color(MUTED_NIGHT))
internal val WIDGET_WARNING = ColorProvider(Color(WARNING_DAY), Color(WARNING_NIGHT))
internal val WIDGET_BACKGROUND = ColorProvider(Color(BACKGROUND_DAY), Color(BACKGROUND_NIGHT))

internal fun chartColors(night: Boolean) = if (night) {
    ChartColors(line = TEXT_NIGHT.toInt(), band = BAND_ARGB, marker = WARNING_NIGHT.toInt())
} else {
    ChartColors(line = TEXT_DAY.toInt(), band = BAND_ARGB, marker = WARNING_DAY.toInt())
}

internal fun rangeColor(extension: WidgetExtension): androidx.glance.unit.ColorProvider? {
    val day = extension.valueColorArgb ?: return null
    return ColorProvider(Color(day), Color(extension.valueColorNightArgb ?: day))
}
