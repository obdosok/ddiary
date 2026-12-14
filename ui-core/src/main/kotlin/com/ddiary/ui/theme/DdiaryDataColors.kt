package com.ddiary.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private const val LIGHT_DATA_GLUCOSE_ARGB = 0xFF2B3036
private const val LIGHT_DATA_FINGERSTICK_ARGB = 0xFF2B3036
private const val LIGHT_DATA_INSULIN_ARGB = 0xFF257DE0
private const val LIGHT_DATA_MEAL_ARGB = 0xFF00B894

private const val DARK_DATA_GLUCOSE_ARGB = 0xFFE6E8EA
private const val DARK_DATA_FINGERSTICK_ARGB = 0xFFE6E8EA
private const val DARK_DATA_INSULIN_ARGB = 0xFF338CED
private const val DARK_DATA_MEAL_ARGB = 0xFF00A888

/**
 * Level A data colours (design system 2.2). Each colour is always paired with its mark shape or
 * label; `dataActivity` is reserved and not part of the theme yet.
 */
@Immutable
data class DdiaryDataColors(
    val dataGlucose: Color,
    val dataFingerstick: Color,
    val dataInsulin: Color,
    val dataMeal: Color,
) {
    companion object {
        internal val light: DdiaryDataColors = DdiaryDataColors(
            dataGlucose = Color(LIGHT_DATA_GLUCOSE_ARGB),
            dataFingerstick = Color(LIGHT_DATA_FINGERSTICK_ARGB),
            dataInsulin = Color(LIGHT_DATA_INSULIN_ARGB),
            dataMeal = Color(LIGHT_DATA_MEAL_ARGB),
        )

        internal val dark: DdiaryDataColors = DdiaryDataColors(
            dataGlucose = Color(DARK_DATA_GLUCOSE_ARGB),
            dataFingerstick = Color(DARK_DATA_FINGERSTICK_ARGB),
            dataInsulin = Color(DARK_DATA_INSULIN_ARGB),
            dataMeal = Color(DARK_DATA_MEAL_ARGB),
        )

        internal fun forDarkTheme(darkTheme: Boolean): DdiaryDataColors = if (darkTheme) dark else light
    }
}

/** Provided by [DdiaryTheme]; read through [DdiaryTheme.dataColors]. */
val LocalDdiaryDataColors: ProvidableCompositionLocal<DdiaryDataColors> = staticCompositionLocalOf {
    error("DdiaryDataColors is not provided; wrap the content in DdiaryTheme")
}
