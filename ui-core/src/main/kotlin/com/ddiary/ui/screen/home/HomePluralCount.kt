package com.ddiary.ui.screen.home

import com.ddiary.domain.insulin.InsulinUnits

internal const val FRACTIONAL_PLURAL_COUNT = 2

// Android plural selection takes an Int; fractional doses use the few/other copy (spec 0013).
internal fun insulinPluralCount(units: InsulinUnits): Int {
    val value = units.units
    val whole = value.toInt()
    return if (value == whole.toDouble()) whole else FRACTIONAL_PLURAL_COUNT
}
