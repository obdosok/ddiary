package com.ddiary.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class DdiaryColorSchemeTest {
    private val light = ddiaryColorScheme(darkTheme = false)
    private val dark = ddiaryColorScheme(darkTheme = true)

    @Test
    fun lightSchemeMatchesDesignSystemSection21() {
        assertRole(0xFFFBFBFA, light.background)
        assertRole(0xFFFFFFFF, light.surface)
        assertRole(0xFFF2F2F0, light.surfaceContainer)
        assertRole(0xFF1B1D1F, light.onSurface)
        assertRole(0xFF5C6166, light.onSurfaceVariant)
        assertRole(0xFFC9CCCF, light.outline)
        assertRole(0xFFE3E5E6, light.outlineVariant)
        assertRole(0xFF5646C8, light.primary)
        assertRole(0xFFFFFFFF, light.onPrimary)
        assertRole(0xFFE6E1FF, light.primaryContainer)
        assertRole(0xFF1E1460, light.onPrimaryContainer)
    }

    @Test
    fun darkSchemeMatchesDesignSystemSection21() {
        assertRole(0xFF14171A, dark.background)
        assertRole(0xFF1B1F23, dark.surface)
        assertRole(0xFF22272C, dark.surfaceContainer)
        assertRole(0xFFE6E8EA, dark.onSurface)
        assertRole(0xFFA3A9AF, dark.onSurfaceVariant)
        assertRole(0xFF3A4047, dark.outline)
        assertRole(0xFF2C3136, dark.outlineVariant)
        assertRole(0xFFB9AEFF, dark.primary)
        assertRole(0xFF241A6B, dark.onPrimary)
        assertRole(0xFF3B2FA0, dark.primaryContainer)
        assertRole(0xFFE6E1FF, dark.onPrimaryContainer)
    }

    @Test
    fun errorFamilyStaysMaterial3Baseline() {
        val lightBaseline = lightColorScheme()
        val darkBaseline = darkColorScheme()
        assertEquals(lightBaseline.error, light.error)
        assertEquals(lightBaseline.onError, light.onError)
        assertEquals(lightBaseline.errorContainer, light.errorContainer)
        assertEquals(lightBaseline.onErrorContainer, light.onErrorContainer)
        assertEquals(darkBaseline.error, dark.error)
        assertEquals(darkBaseline.onError, dark.onError)
        assertEquals(darkBaseline.errorContainer, dark.errorContainer)
        assertEquals(darkBaseline.onErrorContainer, dark.onErrorContainer)
    }

    @Test
    fun lightAndDarkAreSeparateFixedSchemes() {
        assertEquals(ddiaryColorScheme(darkTheme = false), light)
        assertEquals(ddiaryColorScheme(darkTheme = true), dark)
        assertNotEquals(light.background, dark.background)
        assertNotEquals(light.primary, dark.primary)
        assertEquals(Color(0xFFFBFBFA).toArgb(), light.background.toArgb())
    }

    private fun assertRole(expectedArgb: Long, actual: Color) {
        assertEquals(expectedArgb.toInt(), actual.toArgb())
    }
}
