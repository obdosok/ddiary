package com.ddiary.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private const val LIGHT_BACKGROUND_ARGB = 0xFFFBFBFA
private const val LIGHT_SURFACE_ARGB = 0xFFFFFFFF
private const val LIGHT_SURFACE_CONTAINER_ARGB = 0xFFF2F2F0
private const val LIGHT_ON_SURFACE_ARGB = 0xFF1B1D1F
private const val LIGHT_ON_SURFACE_VARIANT_ARGB = 0xFF5C6166
private const val LIGHT_OUTLINE_ARGB = 0xFFC9CCCF
private const val LIGHT_OUTLINE_VARIANT_ARGB = 0xFFE3E5E6
private const val LIGHT_PRIMARY_ARGB = 0xFF5646C8
private const val LIGHT_ON_PRIMARY_ARGB = 0xFFFFFFFF
private const val LIGHT_PRIMARY_CONTAINER_ARGB = 0xFFE6E1FF
private const val LIGHT_ON_PRIMARY_CONTAINER_ARGB = 0xFF1E1460

private const val LIGHT_WARNING_ARGB = 0xFFF2A600
private const val DARK_WARNING_ARGB = 0xFFC98E0A
private const val DARK_LUMINANCE_LIMIT = 0.5f

private const val DARK_BACKGROUND_ARGB = 0xFF14171A
private const val DARK_SURFACE_ARGB = 0xFF1B1F23
private const val DARK_SURFACE_CONTAINER_ARGB = 0xFF22272C
private const val DARK_ON_SURFACE_ARGB = 0xFFE6E8EA
private const val DARK_ON_SURFACE_VARIANT_ARGB = 0xFFA3A9AF
private const val DARK_OUTLINE_ARGB = 0xFF3A4047
private const val DARK_OUTLINE_VARIANT_ARGB = 0xFF2C3136
private const val DARK_PRIMARY_ARGB = 0xFFB9AEFF
private const val DARK_ON_PRIMARY_ARGB = 0xFF241A6B
private const val DARK_PRIMARY_CONTAINER_ARGB = 0xFF3B2FA0
private const val DARK_ON_PRIMARY_CONTAINER_ARGB = 0xFFE6E1FF

// The error family is deliberately left at the Material 3 baseline (design system 2.1).
private val lightScheme: ColorScheme = lightColorScheme(
    background = Color(LIGHT_BACKGROUND_ARGB),
    surface = Color(LIGHT_SURFACE_ARGB),
    surfaceContainer = Color(LIGHT_SURFACE_CONTAINER_ARGB),
    onSurface = Color(LIGHT_ON_SURFACE_ARGB),
    onSurfaceVariant = Color(LIGHT_ON_SURFACE_VARIANT_ARGB),
    outline = Color(LIGHT_OUTLINE_ARGB),
    outlineVariant = Color(LIGHT_OUTLINE_VARIANT_ARGB),
    primary = Color(LIGHT_PRIMARY_ARGB),
    onPrimary = Color(LIGHT_ON_PRIMARY_ARGB),
    primaryContainer = Color(LIGHT_PRIMARY_CONTAINER_ARGB),
    onPrimaryContainer = Color(LIGHT_ON_PRIMARY_CONTAINER_ARGB),
)

private val darkScheme: ColorScheme = darkColorScheme(
    background = Color(DARK_BACKGROUND_ARGB),
    surface = Color(DARK_SURFACE_ARGB),
    surfaceContainer = Color(DARK_SURFACE_CONTAINER_ARGB),
    onSurface = Color(DARK_ON_SURFACE_ARGB),
    onSurfaceVariant = Color(DARK_ON_SURFACE_VARIANT_ARGB),
    outline = Color(DARK_OUTLINE_ARGB),
    outlineVariant = Color(DARK_OUTLINE_VARIANT_ARGB),
    primary = Color(DARK_PRIMARY_ARGB),
    onPrimary = Color(DARK_ON_PRIMARY_ARGB),
    primaryContainer = Color(DARK_PRIMARY_CONTAINER_ARGB),
    onPrimaryContainer = Color(DARK_ON_PRIMARY_CONTAINER_ARGB),
)

internal fun ddiaryColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) darkScheme else lightScheme

/**
 * Level A display tokens mapped to Material 3 roles (docs/specs/0006-ui-core.md).
 *
 * The out-of-range marker is neutral by construction: it maps to surface/onSurface roles, never to
 * the error roles, so an implausible reading is never shown with an alarm treatment.
 */
@Immutable
data class DdiaryColors(
    val glucoseValue: Color,
    val glucoseUnit: Color,
    val outOfRangeContainer: Color,
    val outOfRangeContent: Color,
    val validationError: Color,
    val validationErrorContainer: Color,
    val validationErrorOnContainer: Color,
    val screenBackground: Color,
    val divider: Color,
    val warning: Color,
) {
    companion object {
        fun from(colorScheme: ColorScheme): DdiaryColors = DdiaryColors(
            glucoseValue = colorScheme.onSurface,
            glucoseUnit = colorScheme.onSurfaceVariant,
            outOfRangeContainer = colorScheme.surfaceContainer,
            outOfRangeContent = colorScheme.onSurfaceVariant,
            validationError = colorScheme.error,
            validationErrorContainer = colorScheme.errorContainer,
            validationErrorOnContainer = colorScheme.onErrorContainer,
            screenBackground = colorScheme.background,
            divider = colorScheme.outlineVariant,
            warning = if (colorScheme.background.luminance() < DARK_LUMINANCE_LIMIT) {
                Color(DARK_WARNING_ARGB)
            } else {
                Color(LIGHT_WARNING_ARGB)
            },
        )
    }
}
