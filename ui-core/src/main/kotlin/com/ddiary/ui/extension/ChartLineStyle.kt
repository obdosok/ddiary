package com.ddiary.ui.extension

import androidx.compose.ui.graphics.Color

/**
 * Line style exposed through [ChartSlots]: colour and stroke-width multiplier relative to the
 * Level A line (docs/specs/0006-ui-core.md).
 */
data class ChartLineStyle(val color: Color, val widthScale: Float = 1f)
