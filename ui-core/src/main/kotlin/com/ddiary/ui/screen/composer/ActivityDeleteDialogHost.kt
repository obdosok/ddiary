package com.ddiary.ui.screen.composer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The activity delete confirmation, hosted once by the app shell so it shows over the composer sheet
 * and over the chart (docs/specs/ui/0018-activity-band-and-manual-activity.md section 4).
 */
@Composable
fun activityDeleteDialogHost(viewModel: ComposerViewModel) {
    val deleting = viewModel.activityForm.deleting
    val request by deleting.request.collectAsStateWithLifecycle()
    request?.let { current ->
        deleteRecordDialog(prompt = current.prompt, onCancel = deleting::onDismissed, onConfirm = deleting::onConfirmed)
    }
}
