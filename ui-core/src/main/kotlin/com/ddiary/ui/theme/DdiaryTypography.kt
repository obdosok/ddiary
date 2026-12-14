package com.ddiary.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

private const val VALUE_HERO_SIZE_SP = 56
private const val VALUE_HERO_LINE_HEIGHT_SP = 64
private const val VALUE_LARGE_SIZE_SP = 28
private const val VALUE_LARGE_LINE_HEIGHT_SP = 36
private const val VALUE_TILE_SIZE_SP = 22
private const val VALUE_TILE_LINE_HEIGHT_SP = 28
private const val TITLE_SIZE_SP = 16
private const val TITLE_LINE_HEIGHT_SP = 24
private const val BODY_SIZE_SP = 16
private const val BODY_LINE_HEIGHT_SP = 24
private const val LABEL_SIZE_SP = 14
private const val LABEL_LINE_HEIGHT_SP = 20
private const val META_SIZE_SP = 12
private const val META_LINE_HEIGHT_SP = 16
private const val TABULAR_FIGURES = "tnum"

/** Typography tokens of the design system (section 3), each built on its Material 3 base. */
@Immutable
data class DdiaryTypography(
    val valueHero: TextStyle,
    val valueLarge: TextStyle,
    val valueTile: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val meta: TextStyle,
) {
    companion object {
        fun from(typography: Typography): DdiaryTypography = DdiaryTypography(
            valueHero = typography.displayMedium.tabular(VALUE_HERO_SIZE_SP, VALUE_HERO_LINE_HEIGHT_SP),
            valueLarge = typography.headlineMedium.tabular(VALUE_LARGE_SIZE_SP, VALUE_LARGE_LINE_HEIGHT_SP),
            valueTile = typography.titleLarge.tabular(VALUE_TILE_SIZE_SP, VALUE_TILE_LINE_HEIGHT_SP),
            title = typography.titleMedium.sized(TITLE_SIZE_SP, TITLE_LINE_HEIGHT_SP),
            body = typography.bodyLarge.sized(BODY_SIZE_SP, BODY_LINE_HEIGHT_SP),
            label = typography.labelLarge.sized(LABEL_SIZE_SP, LABEL_LINE_HEIGHT_SP),
            meta = typography.bodySmall.tabular(META_SIZE_SP, META_LINE_HEIGHT_SP),
        )
    }
}

private fun TextStyle.sized(sizeSp: Int, lineHeightSp: Int): TextStyle = copy(
    fontSize = sizeSp.sp,
    lineHeight = lineHeightSp.sp,
)

private fun TextStyle.tabular(sizeSp: Int, lineHeightSp: Int): TextStyle =
    sized(sizeSp, lineHeightSp).copy(fontFeatureSettings = TABULAR_FIGURES)

/** Material 3 typography with the design-system token styles on their base roles. */
internal val ddiaryTypography: Typography = DdiaryTypography.from(Typography()).let { tokens ->
    Typography().copy(
        displayMedium = tokens.valueHero,
        headlineMedium = tokens.valueLarge,
        titleLarge = tokens.valueTile,
        titleMedium = tokens.title,
        bodyLarge = tokens.body,
        labelLarge = tokens.label,
        bodySmall = tokens.meta,
    )
}
