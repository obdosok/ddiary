package com.ddiary.ui.theme

import androidx.compose.material3.Typography
import kotlin.test.Test
import kotlin.test.assertEquals

class DdiaryTypographyTest {
    @Test
    fun mapsEveryTextRoleToItsMaterial3Style() {
        val typography = Typography()

        val tokens = DdiaryTypography.from(typography)

        assertEquals(typography.headlineSmall, tokens.screenTitle)
        assertEquals(typography.titleMedium, tokens.sectionTitle)
        assertEquals(typography.headlineMedium, tokens.glucoseValue)
        assertEquals(typography.bodyLarge, tokens.body)
        assertEquals(typography.labelLarge, tokens.label)
        assertEquals(typography.labelMedium, tokens.marker)
        assertEquals(typography.bodySmall, tokens.supporting)
    }
}
