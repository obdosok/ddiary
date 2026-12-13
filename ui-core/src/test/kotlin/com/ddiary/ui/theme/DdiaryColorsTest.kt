package com.ddiary.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals

class DdiaryColorsTest {
    @Test
    fun mapsEveryDisplayTokenToItsMaterial3RoleInTheLightScheme() {
        val scheme = lightColorScheme()

        val colors = DdiaryColors.from(scheme)

        assertEquals(scheme.onSurface, colors.glucoseValue)
        assertEquals(scheme.onSurfaceVariant, colors.glucoseUnit)
        assertEquals(scheme.surfaceVariant, colors.outOfRangeContainer)
        assertEquals(scheme.onSurfaceVariant, colors.outOfRangeContent)
        assertEquals(scheme.error, colors.validationError)
        assertEquals(scheme.errorContainer, colors.validationErrorContainer)
        assertEquals(scheme.onErrorContainer, colors.validationErrorOnContainer)
        assertEquals(scheme.background, colors.screenBackground)
        assertEquals(scheme.outlineVariant, colors.divider)
    }

    @Test
    fun mapsTheDarkSchemeWithoutUsingAlarmColorsForTheOutOfRangeMarker() {
        val scheme = darkColorScheme()

        val colors = DdiaryColors.from(scheme)

        assertEquals(scheme.onSurface, colors.glucoseValue)
        assertEquals(scheme.surfaceVariant, colors.outOfRangeContainer)
        assertEquals(scheme.onSurfaceVariant, colors.outOfRangeContent)
    }
}
