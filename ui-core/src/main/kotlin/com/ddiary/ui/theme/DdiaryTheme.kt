package com.ddiary.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Root Level A theme: the design-system tokens (docs/specs/ui/design-system.md) selected by the
 * system light/dark setting, exposed as the `DdiaryTheme { }` wrapper over `MaterialTheme`
 * (docs/specs/0006-ui-core.md).
 *
 * Dynamic colour (Material You) is deliberately not used, so the neutral out-of-range marker and
 * the data colours keep a predictable contrast.
 */
object DdiaryTheme {
    /** Level A data colours for the active scheme; the only supported way to read them. */
    val dataColors: DdiaryDataColors
        @Composable
        @ReadOnlyComposable
        get() = LocalDdiaryDataColors.current

    @Composable
    operator fun invoke(
        darkTheme: Boolean = isSystemInDarkTheme(),
        content: @Composable () -> Unit,
    ) {
        CompositionLocalProvider(
            LocalDdiaryDataColors provides DdiaryDataColors.forDarkTheme(darkTheme),
        ) {
            MaterialTheme(
                colorScheme = ddiaryColorScheme(darkTheme),
                typography = ddiaryTypography,
                shapes = DdiaryShapes.materialShapes,
                content = content,
            )
        }
    }
}
