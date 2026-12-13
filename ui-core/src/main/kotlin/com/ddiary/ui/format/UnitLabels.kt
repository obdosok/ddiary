package com.ddiary.ui.format

import com.ddiary.domain.glucose.DisplayUnit

/** Localized unit labels supplied from string resources; the formatter itself contains no copy. */
data class UnitLabels(val mgDl: String, val mmolL: String) {
    fun labelFor(unit: DisplayUnit): String = when (unit) {
        DisplayUnit.MG_DL -> mgDl
        DisplayUnit.MMOL_L -> mmolL
    }
}
