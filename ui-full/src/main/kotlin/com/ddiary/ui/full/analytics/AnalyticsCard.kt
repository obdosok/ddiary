package com.ddiary.ui.full.analytics

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** The card surface of the Analytics screen; [color] tints the low-data card. */
@Composable
internal fun analyticsCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    Surface(modifier = modifier, color = color, shape = MaterialTheme.shapes.medium, content = content)
}

/**
 * Resource text that is a format string without arguments (`%%` stays a literal percent): it goes
 * through `getString(id, *args)` so the escapes are resolved.
 */
@Composable
internal fun formattedString(id: Int, vararg args: Any): String =
    LocalContext.current.resources.getString(id, *args)
