package com.ddiary.ui.screen.composer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager

/** Where the open meal name field is, in the window; null while it is closed. */
internal class NameFieldTracker {
    var fieldBounds: Rect? = null
}

internal val LocalNameFieldTracker = staticCompositionLocalOf<NameFieldTracker?> { null }

/**
 * A tap anywhere else on the sheet ends the name editing (T10.86): Compose keeps the focus on such taps. The tap
 * still reaches what was tapped; a drag does not count.
 */
@Composable
internal fun Modifier.closesNameFieldOnOutsideTap(tracker: NameFieldTracker): Modifier {
    val focusManager = LocalFocusManager.current
    var sheet by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onGloballyPositioned { sheet = it }.pointerInput(tracker) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            val bounds = tracker.fieldBounds ?: return@awaitEachGesture
            val tapped = sheet?.localToWindow(up.position) ?: return@awaitEachGesture
            if (!bounds.contains(tapped)) focusManager.clearFocus()
        }
    }
}
