package com.ddiary.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DdiaryTypographyTest {
    private val tokens = DdiaryTypography.from(Typography())

    @Test
    fun tokensMatchDesignSystemSection3() {
        assertSize(tokens.valueHero, 56f, 64f)
        assertSize(tokens.valueLarge, 28f, 36f)
        assertSize(tokens.valueTile, 22f, 28f)
        assertSize(tokens.title, 16f, 24f)
        assertSize(tokens.body, 16f, 24f)
        assertSize(tokens.label, 14f, 20f)
        assertSize(tokens.meta, 12f, 16f)
    }

    @Test
    fun tabularFiguresAreEnabledOnlyOnTheTokensMarkedTnum() {
        listOf(tokens.valueHero, tokens.valueLarge, tokens.valueTile, tokens.meta).forEach { style ->
            assertEquals("tnum", style.fontFeatureSettings)
        }
        listOf(tokens.title, tokens.body, tokens.label).forEach { style ->
            assertFalse(style.fontFeatureSettings?.contains("tnum") == true)
        }
    }

    @Test
    fun tokensAreBuiltOnTheirMaterial3Bases() {
        val base = Typography()
        assertSameStyle(base.displayMedium, tokens.valueHero)
        assertSameStyle(base.headlineMedium, tokens.valueLarge)
        assertSameStyle(base.titleLarge, tokens.valueTile)
        assertSameStyle(base.titleMedium, tokens.title)
        assertSameStyle(base.bodyLarge, tokens.body)
        assertSameStyle(base.labelLarge, tokens.label)
        assertSameStyle(base.bodySmall, tokens.meta)
    }

    @Test
    fun materialTypographyCarriesTheDesignSystemTokens() {
        val material = ddiaryTypography
        assertSize(material.displayMedium, 56f, 64f)
        assertSize(material.headlineMedium, 28f, 36f)
        assertSize(material.titleLarge, 22f, 28f)
        assertSize(material.titleMedium, 16f, 24f)
        assertSize(material.bodyLarge, 16f, 24f)
        assertSize(material.labelLarge, 14f, 20f)
        assertSize(material.bodySmall, 12f, 16f)
        assertTrue(material.displayMedium.fontFeatureSettings == "tnum")
    }

    @Test
    fun fromThemedMaterialTypographyIsIdempotent() {
        assertEquals(tokens, DdiaryTypography.from(ddiaryTypography))
    }

    private fun assertSize(style: TextStyle, expectedSize: Float, expectedLineHeight: Float) {
        assertEquals(expectedSize.sp, style.fontSize)
        assertEquals(expectedLineHeight.sp, style.lineHeight)
    }

    private fun assertSameStyle(base: TextStyle, token: TextStyle) {
        assertEquals(base.fontFamily, token.fontFamily)
        assertEquals(base.fontWeight, token.fontWeight)
        assertEquals(base.letterSpacing, token.letterSpacing)
    }
}
