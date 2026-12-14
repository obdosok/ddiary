package com.ddiary.ui.screen.manualglucose

import android.content.res.Resources
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale

data class ManualGlucoseDisplay(val unit: DisplayUnit, val formatter: GlucoseFormatter)

internal fun glucoseDisplay(resources: Resources, locale: Locale, displayUnit: DisplayUnit): ManualGlucoseDisplay {
    val labels = UnitLabels(
        mgDl = resources.getString(R.string.manual_glucose_unit_mg_dl),
        mmolL = resources.getString(R.string.manual_glucose_unit_mmol_l),
    )
    return ManualGlucoseDisplay(unit = displayUnit, formatter = GlucoseFormatter(locale, labels))
}
