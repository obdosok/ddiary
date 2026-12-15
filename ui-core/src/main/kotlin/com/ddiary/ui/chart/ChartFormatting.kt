package com.ddiary.ui.chart

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import java.util.Locale

/** Display unit, value formatter, and locale used by the chart labels. */
data class ChartFormatting(
    val unit: DisplayUnit,
    val formatter: GlucoseFormatter,
    val locale: Locale,
)
