package com.ddiary.ui.screen.manualglucose

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter

data class ManualGlucoseDisplay(val unit: DisplayUnit, val formatter: GlucoseFormatter)
