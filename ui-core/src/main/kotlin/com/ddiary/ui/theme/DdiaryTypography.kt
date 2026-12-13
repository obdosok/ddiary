package com.ddiary.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle

/** Text roles mapped to Material 3 typography styles (docs/specs/0006-ui-core.md). */
@Immutable
data class DdiaryTypography(
    val screenTitle: TextStyle,
    val sectionTitle: TextStyle,
    val glucoseValue: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val marker: TextStyle,
    val supporting: TextStyle,
) {
    companion object {
        fun from(typography: Typography): DdiaryTypography = DdiaryTypography(
            screenTitle = typography.headlineSmall,
            sectionTitle = typography.titleMedium,
            glucoseValue = typography.headlineMedium,
            body = typography.bodyLarge,
            label = typography.labelLarge,
            marker = typography.labelMedium,
            supporting = typography.bodySmall,
        )
    }
}
