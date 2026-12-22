package com.ddiary.ui.screen.pen

import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val CLOSE_AFTER_MS = 8_000L
private const val MAX_HEIGHT_SHARE = 0.8f
private val FLICK_PER_SECOND = 125.dp
private val HANDLE_WIDTH = 32.dp
private val HANDLE_HEIGHT = 4.dp

/**
 * Reading, Result, Nothing new and Error as a card at the bottom of the screen. It has its own window, because an
 * open sheet or dialog is a window too, and the card must lie above it (UI spec 0009 section 2).
 */
@Composable
internal fun penCard(state: PenSheetUiState, controller: PenSheetController) {
    var touches by remember { mutableIntStateOf(0) }
    var isTouched by remember { mutableStateOf(false) }
    closeByItself(state, controller, touches, isTouched)
    // Read here: the card's own window would answer with its own size.
    val screenHeight = LocalWindowInfo.current.containerSize.height
    val maxHeight = with(LocalDensity.current) { (screenHeight * MAX_HEIGHT_SHARE).toDp() }
    // Focusable, so that back reaches the card; a text field under it gets the focus back when the card closes.
    Dialog(
        onDismissRequest = controller::onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        bottomWindowWithoutScrim()
        var dragged by remember { mutableFloatStateOf(0f) }
        val dismissAfter = with(LocalDensity.current) { DdiaryDimensions.listRowMinHeight.toPx() }
        val flick = with(LocalDensity.current) { FLICK_PER_SECOND.toPx() }
        val close = stringResource(R.string.nfc_pen_close)
        Surface(
            modifier = Modifier
                .padding(DdiaryDimensions.space3)
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .offset { IntOffset(0, dragged.roundToInt()) }
                .draggable(
                    state = rememberDraggableState { dragged = (dragged + it).coerceAtLeast(0f) },
                    orientation = Orientation.Vertical,
                    enabled = state.isDismissible,
                    onDragStopped = { velocity ->
                        if (dragged > dismissAfter || (dragged > 0f && velocity > flick)) controller.onDismiss()
                        dragged = 0f
                    },
                )
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val pressed = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                            if (pressed && !isTouched) touches++
                            isTouched = pressed
                        }
                    }
                }
                .closeAction(close, state.isDismissible, controller::onDismiss),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = DdiaryDimensions.space2,
        ) {
            Column {
                if (state.isDismissible) swipeHandle()
                penCardContent(state, controller)
            }
        }
    }
}

/** Closing for a screen reader, which has no swipe down. */
private fun Modifier.closeAction(label: String, enabled: Boolean, onClose: () -> Unit): Modifier = semantics {
    if (enabled) {
        customActions = listOf(
            CustomAccessibilityAction(label) {
                onClose()
                true
            },
        )
    }
}

/** The sign that a swipe down closes the card. */
@Composable
private fun ColumnScope.swipeHandle() {
    Box(
        modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .padding(top = DdiaryDimensions.space2)
            .size(HANDLE_WIDTH, HANDLE_HEIGHT)
            .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}

/**
 * Result and Nothing new close after a while: the doses are saved already. Every touch and every change starts the
 * time again; a finger on the card, a write and a failed write stop it (UI spec 0009 section 2, "Closing the card").
 */
@Composable
private fun closeByItself(state: PenSheetUiState, controller: PenSheetController, touches: Int, isTouched: Boolean) {
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        originalTimeoutMillis = CLOSE_AFTER_MS,
        containsIcons = true,
        containsText = true,
        containsControls = true,
    ) ?: CLOSE_AFTER_MS
    val result = state as? PenSheetUiState.Result ?: return
    if (isTouched || result.isBusy || result.actionFailed) return
    LaunchedEffect(result, touches, timeout) {
        delay(timeout)
        controller.onDismiss()
    }
}

@Composable
private fun bottomWindowWithoutScrim() {
    val window = (LocalView.current.parent as DialogWindowProvider).window
    SideEffect {
        window.setGravity(Gravity.BOTTOM)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
}
