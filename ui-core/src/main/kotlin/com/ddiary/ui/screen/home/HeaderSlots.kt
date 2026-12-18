package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable

/** Level A header extension content from `ChartSlots` (docs/specs/0006-ui-core.md). */
internal data class HeaderSlots(
    val trailing: (@Composable () -> Unit)? = null,
    val delta: (@Composable () -> Unit)? = null,
    val meta: (@Composable () -> Unit)? = null,
)
