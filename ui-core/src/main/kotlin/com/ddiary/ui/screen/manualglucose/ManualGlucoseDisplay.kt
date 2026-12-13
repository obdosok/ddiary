package com.ddiary.ui.screen.manualglucose

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter

/** Screen-local unit plus formatter, keeping the constructor within the limit (docs/specs/0006-ui-core.md). */
data class ManualGlucoseDisplay(val unit: DisplayUnit, val formatter: GlucoseFormatter)
