package com.ddiary.ui.screen.composer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged

/**
 * Wrapper modifier for a field plus its suggestion list: while focus is inside, the whole wrapper is brought
 * into view each time [revealKey] changes, so the list is not hidden behind the keyboard (T04.30).
 * A null key reveals nothing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun revealWhileFocused(revealKey: Any?): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(revealKey, focused) {
        if (focused && revealKey != null) requester.bringIntoView()
    }
    return Modifier.onFocusChanged { focused = it.hasFocus }.bringIntoViewRequester(requester)
}
