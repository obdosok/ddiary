package com.ddiary.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * Root Level A theme: the Material 3 baseline schemes selected by the system setting.
 *
 * Dynamic color is deliberately absent in EP01 so the neutral out-of-range marker keeps a
 * predictable contrast (docs/specs/0006-ui-core.md). It is a callable object so `DdiaryTheme { }`
 * keeps the Compose theme name while detekt's no-type-resolution `FunctionNaming` rule stays green.
 */
object DdiaryTheme {
    @Composable
    operator fun invoke(
        darkTheme: Boolean = isSystemInDarkTheme(),
        content: @Composable () -> Unit,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme(),
            content = content,
        )
    }
}
