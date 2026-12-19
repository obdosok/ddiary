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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/**
 * The NFC pen sheet the app shell hosts above the current screen; it shows nothing while the controller is hidden
 * (docs/specs/ui/0009-nfc-pen-scan-flow.md sections 2 and 4). A dose log only: no text suggests a dose.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun penSheet(controller: PenSheetController) {
    val state by controller.state.collectAsStateWithLifecycle()
    if (state is PenSheetUiState.Hidden) return
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        // The sheet cannot be dismissed by a swipe while it reads or writes.
        confirmValueChange = { target -> target != SheetValue.Hidden || controller.state.value.isDismissible },
    )
    ModalBottomSheet(onDismissRequest = controller::onDismiss, sheetState = sheetState) {
        penSheetContent(state = state, controller = controller)
    }
}

private val PenSheetUiState.isDismissible: Boolean
    get() = when (this) {
        PenSheetUiState.Reading -> false
        is PenSheetUiState.NewPen -> !isSaving
        is PenSheetUiState.Result -> !isBusy
        else -> true
    }

@Composable
internal fun penSheetContent(state: PenSheetUiState, controller: PenSheetController) {
    when (state) {
        PenSheetUiState.Hidden -> Unit
        PenSheetUiState.Reading -> readingContent()
        is PenSheetUiState.NewPen -> newPenContent(state, controller)
        is PenSheetUiState.Result -> resultContent(state, controller)
        is PenSheetUiState.Error -> errorContent(state.error, onDone = controller::onDismiss)
    }
}

@Composable
private fun readingContent() {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val reading = stringResource(R.string.nfc_pen_reading)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(DdiaryDimensions.screenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        CircularProgressIndicator(modifier = Modifier.clearAndSetSemantics { contentDescription = reading })
        Text(
            text = reading,
            style = typography.title,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Text(text = stringResource(R.string.nfc_pen_reading_hint), style = typography.body)
    }
}

@Composable
private fun errorContent(error: PenSheetError, onDone: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val title = stringResource(
        when (error) {
            PenSheetError.TAG_LOST -> R.string.nfc_pen_error_lost_title
            PenSheetError.NOT_A_PEN -> R.string.nfc_pen_error_not_pen
            PenSheetError.UNSUPPORTED -> R.string.nfc_pen_error_unsupported
            PenSheetError.GENERIC -> R.string.nfc_pen_error_generic
        },
    )
    penSheetFrame(
        footer = { primaryAction(text = stringResource(R.string.nfc_pen_got_it), onClick = onDone) },
    ) {
        Text(
            text = title,
            style = typography.title,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        if (error == PenSheetError.TAG_LOST) {
            Text(text = stringResource(R.string.nfc_pen_error_lost_text), style = typography.body)
        }
    }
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
