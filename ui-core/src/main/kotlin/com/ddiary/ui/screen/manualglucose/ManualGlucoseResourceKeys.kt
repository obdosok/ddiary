package com.ddiary.ui.screen.manualglucose

import com.ddiary.domain.glucose.DisplayUnit

internal val ManualGlucoseValidationError.messageRes: Int
    get() = when (this) {
        ManualGlucoseValidationError.REQUIRED -> com.ddiary.ui.R.string.manual_glucose_error_required
        ManualGlucoseValidationError.NOT_A_NUMBER -> com.ddiary.ui.R.string.manual_glucose_error_not_a_number
        ManualGlucoseValidationError.NOT_POSITIVE -> com.ddiary.ui.R.string.manual_glucose_error_not_positive
    }

internal val DisplayUnit.hintRes: Int
    get() = when (this) {
        DisplayUnit.MG_DL -> com.ddiary.ui.R.string.manual_glucose_value_hint_mg_dl
        DisplayUnit.MMOL_L -> com.ddiary.ui.R.string.manual_glucose_value_hint_mmol_l
    }

internal val DisplayUnit.unitLabelRes: Int
    get() = when (this) {
        DisplayUnit.MG_DL -> com.ddiary.ui.R.string.manual_glucose_unit_mg_dl
        DisplayUnit.MMOL_L -> com.ddiary.ui.R.string.manual_glucose_unit_mmol_l
    }
