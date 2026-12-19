package com.ddiary.ui.screen.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ddiary.ui.R
import com.ddiary.ui.component.TimelineRowContent
import com.ddiary.ui.component.timelineRow
import com.ddiary.ui.photo.MealPhotoThumbnailSource
import com.ddiary.ui.photo.photoThumbnail
import androidx.compose.ui.unit.dp

private val ROW_THUMBNAIL_SIZE = 40.dp

/** Maps one History row onto the shared `TimelineRow` (UI spec 0004). */
@Composable
internal fun historyRow(
    row: HistoryRowUi,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    photoThumbnails: MealPhotoThumbnailSource? = null,
) {
    timelineRow(
        row = TimelineRowContent(
            kind = row.kind,
            title = row.title,
            eventTimeText = row.eventTimeText,
            subtitleText = row.subtitle,
            isOutOfRange = row.isOutOfRange,
        ),
        modifier = modifier,
        onClick = onClick,
        onClickLabel = stringResource(R.string.history_row_edit_action),
        thumbnail = row.photoRef?.let { ref ->
            {
                photoThumbnail(
                    ref = ref,
                    source = photoThumbnails,
                    description = stringResource(R.string.ai_photo_cover),
                    size = ROW_THUMBNAIL_SIZE,
                )
            }
        },
    )
}
