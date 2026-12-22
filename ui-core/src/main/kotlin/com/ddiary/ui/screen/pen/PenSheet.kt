package com.ddiary.ui.screen.pen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.theme.DdiaryDimensions

/**
 * What the app shell hosts above the current screen for the NFC pen: New pen is a modal sheet, every other state is
 * a pop-up card (docs/specs/ui/0009-nfc-pen-scan-flow.md sections 2 and 4). A dose log only: no text suggests a dose.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun penSheet(controller: PenSheetController) {
    val state by controller.state.collectAsStateWithLifecycle()
    val readId by controller.readId.collectAsStateWithLifecycle()
    when (val current = state) {
        PenSheetUiState.Hidden -> Unit
        is PenSheetUiState.NewPen -> {
            val sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                // The sheet cannot be dismissed by a swipe while it writes.
                confirmValueChange = { target -> target != SheetValue.Hidden || controller.state.value.isDismissible },
            )
            ModalBottomSheet(onDismissRequest = controller::onDismiss, sheetState = sheetState) {
                newPenContent(current, controller)
            }
        }
        // A new window per read, so it lies above whatever was opened since the previous one.
        else -> key(readId) { penCard(current, controller) }
    }
}

internal val PenSheetUiState.isDismissible: Boolean
    get() = when (this) {
        PenSheetUiState.Reading -> false
        is PenSheetUiState.NewPen -> !isSaving
        is PenSheetUiState.Result -> !isBusy
        else -> true
    }

/** A scrolling body with a footer that stays visible at large font scales (UI spec 0009 section 7). */
@Composable
internal fun penSheetFrame(footer: @Composable () -> Unit, body: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DdiaryDimensions.screenPadding)
            .padding(bottom = DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            body()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            footer()
        }
    }
}

@Composable
internal fun primaryAction(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.primaryActionHeight),
    ) {
        Text(text = text)
    }
}

@Composable
internal fun secondaryAction(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = DdiaryDimensions.primaryActionHeight),
    ) {
        Text(text = text)
    }
}
