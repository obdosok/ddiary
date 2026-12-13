package com.ddiary.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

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
) {
    companion object {
        fun from(colorScheme: ColorScheme): DdiaryColors = DdiaryColors(
            glucoseValue = colorScheme.onSurface,
            glucoseUnit = colorScheme.onSurfaceVariant,
            outOfRangeContainer = colorScheme.surfaceVariant,
            outOfRangeContent = colorScheme.onSurfaceVariant,
            validationError = colorScheme.error,
            validationErrorContainer = colorScheme.errorContainer,
            validationErrorOnContainer = colorScheme.onErrorContainer,
            screenBackground = colorScheme.background,
            divider = colorScheme.outlineVariant,
        )
    }
}
