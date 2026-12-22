package com.ddiary.ui.screen.pen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** What the card shows in each state; New pen is a sheet and has no card. */
@Composable
internal fun penCardContent(state: PenSheetUiState, controller: PenSheetController) {
    when (state) {
        PenSheetUiState.Reading -> readingContent()
        is PenSheetUiState.Result -> resultContent(state, controller)
        is PenSheetUiState.Error -> errorContent(state.error)
        PenSheetUiState.Hidden, is PenSheetUiState.NewPen -> Unit
    }
}

@Composable
internal fun cardTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = DdiaryTypography.from(MaterialTheme.typography).title,
        modifier = modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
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
        cardTitle(reading)
        Text(text = stringResource(R.string.nfc_pen_reading_hint), style = typography.body)
    }
}

@Composable
private fun errorContent(error: PenSheetError) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Only a text too long for the card scrolls, so that a swipe down otherwise closes it.
            .verticalScroll(scroll, enabled = scroll.maxValue > 0)
            .padding(DdiaryDimensions.screenPadding),
        verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
    ) {
        cardTitle(
            stringResource(
                when (error) {
                    PenSheetError.TAG_LOST -> R.string.nfc_pen_error_lost_title
                    PenSheetError.NOT_A_PEN -> R.string.nfc_pen_error_not_pen
                    PenSheetError.UNSUPPORTED -> R.string.nfc_pen_error_unsupported
                    PenSheetError.GENERIC -> R.string.nfc_pen_error_generic
                },
            ),
        )
        if (error == PenSheetError.TAG_LOST) {
            Text(text = stringResource(R.string.nfc_pen_error_lost_text), style = typography.body)
        }
    }
}
