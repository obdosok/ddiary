package com.ddiary.ui.screen.composer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.ui.R
import com.ddiary.ui.theme.DdiaryColors
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val BARCODE_GLYPH_WIDTH = 22.dp
private val BARCODE_GLYPH_HEIGHT = 16.dp
private const val BAR_COUNT = 7
private const val THICK_BAR_EVERY = 3
private const val THICK_SHARE = 0.8f
private const val THIN_SHARE = 0.4f
private const val DISABLED_ALPHA = 0.38f

/** Whether the barcode button is offered: at least one of its two rows can work here (UI spec 0003 section 9). */
internal fun MealFormController.labelSheetOffered(launcher: MealPhotoLauncher?): Boolean =
    barcodeWired && (scanAvailable || (launcher != null && labelPhotoWired))

/** The barcode button next to the camera button; it opens the Label sheet. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun mealBarcodeButton(controller: MealFormController, enabled: Boolean) {
    val label = stringResource(R.string.ai_cd_label)
    Box(
        modifier = Modifier
            .size(DdiaryDimensions.minTouchTarget)
            .semantics { contentDescription = label }
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = controller::onLabelSheetOpened),
        contentAlignment = Alignment.Center,
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DISABLED_ALPHA)
        Canvas(modifier = Modifier.size(BARCODE_GLYPH_WIDTH, BARCODE_GLYPH_HEIGHT)) {
            val pitch = size.width / BAR_COUNT
            repeat(BAR_COUNT) { index ->
                val width = pitch * (if (index % THICK_BAR_EVERY == 0) THICK_SHARE else THIN_SHARE)
                val x = index * pitch + width / 2
                drawLine(color, Offset(x, 0f), Offset(x, size.height), width)
            }
        }
    }
}

/** The Label sheet (design canvas artboard 7): the two ways to read a packaged food, and the not-found note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun mealLabelSheet(state: MealFormUiState, controller: MealFormController, launcher: MealPhotoLauncher?) {
    if (!state.barcode.sheetOpen) return
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val colors = DdiaryColors.from(MaterialTheme.colorScheme)
    val enabled = !state.barcode.busy && state.canChangePhotos()
    ModalBottomSheet(
        onDismissRequest = controller::onLabelSheetDismissed,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(horizontal = DdiaryDimensions.space4),
            verticalArrangement = Arrangement.spacedBy(DdiaryDimensions.space3),
        ) {
            Text(
                text = stringResource(R.string.ai_label_sheet_title),
                style = typography.title,
                modifier = Modifier.semantics { heading() },
            )
            if (state.barcode.noteVisible) {
                Text(
                    text = stringResource(R.string.ai_barcode_note),
                    style = typography.meta,
                    color = colors.glucoseUnit,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (state.barcode.unreadable) {
                Text(
                    text = stringResource(R.string.ai_barcode_unreadable),
                    style = typography.body,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            state.barcode.notFound?.let {
                Text(
                    text = stringResource(R.string.ai_barcode_not_found, it),
                    style = typography.body,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            formGroup(caption = null) {
                if (controller.scanAvailable) {
                    val scan = controller::onBarcodeScanClicked
                    labelRow(R.string.ai_label_scan, R.string.ai_label_scan_hint, enabled, scan)
                }
                if (launcher != null && controller.labelPhotoWired) {
                    if (controller.scanAvailable) groupDivider()
                    labelRow(R.string.ai_label_photo, R.string.ai_label_photo_hint, enabled, launcher.label)
                }
            }
        }
    }
}

@Composable
private fun labelRow(title: Int, hint: Int, enabled: Boolean, onClick: () -> Unit) {
    suggestionRow(
        content = SuggestionRowContent(title = stringResource(title), subtitle = stringResource(hint)),
        enabled = enabled,
        onClick = onClick,
    )
}
