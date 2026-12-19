package com.ddiary.ui.full.cgm

import androidx.annotation.StringRes
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.full.R
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

/** The three dialogs of UI spec 0010 section 4; each focuses its title when it opens. */
@Composable
internal fun directCgmDialog(dialog: DirectCgmDialog, actions: DirectCgmActions) {
    when (dialog) {
        is DirectCgmDialog.TakeOver -> confirmDialog(
            texts = DialogTexts(
                title = R.string.cgm_direct_takeover_title,
                message = R.string.cgm_direct_takeover_message,
                dismiss = CoreR.string.common_cancel,
                confirm = R.string.cgm_direct_takeover_confirm,
            ),
            onDismiss = actions.onDismissDialog,
            onConfirm = actions.onTakeOverConfirm,
        )
        DirectCgmDialog.Release -> confirmDialog(
            texts = DialogTexts(
                title = R.string.cgm_direct_release,
                message = R.string.cgm_direct_release_message,
                dismiss = CoreR.string.common_cancel,
                confirm = R.string.cgm_direct_release_confirm,
            ),
            onDismiss = actions.onDismissDialog,
            onConfirm = actions.onReleaseConfirm,
        )
        DirectCgmDialog.Oop2SignatureChanged -> confirmDialog(
            texts = DialogTexts(
                title = R.string.cgm_direct_oop2_changed,
                message = R.string.cgm_direct_oop2_changed_message,
                dismiss = CoreR.string.new_source_not_now,
                confirm = R.string.cgm_direct_oop2_trust,
            ),
            onDismiss = actions.onDismissDialog,
            onConfirm = actions.onTrustOop2,
        )
    }
}

private data class DialogTexts(
    @StringRes val title: Int,
    @StringRes val message: Int,
    @StringRes val dismiss: Int,
    @StringRes val confirm: Int,
)

@Composable
private fun confirmDialog(texts: DialogTexts, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    val titleFocus = remember { FocusRequester() }
    val buttonModifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(texts.title),
                style = typography.title,
                modifier = Modifier
                    .focusRequester(titleFocus)
                    .focusable()
                    .semantics { heading() },
            )
        },
        text = { Text(text = stringResource(texts.message)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = buttonModifier) {
                Text(text = stringResource(texts.confirm), style = typography.label)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = buttonModifier) {
                Text(text = stringResource(texts.dismiss), style = typography.label)
            }
        },
    )
    LaunchedEffect(titleFocus) { titleFocus.requestFocus() }
}
