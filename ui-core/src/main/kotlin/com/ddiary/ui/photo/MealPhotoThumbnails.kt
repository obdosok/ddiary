package com.ddiary.ui.photo

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ddiary.diary.PhotoRef

private val THUMBNAIL_CORNER = 8.dp

/** A square preview of [ref]; an empty tile until it loads, and [description] names it for screen readers. */
@Composable
internal fun photoThumbnail(
    ref: PhotoRef,
    source: MealPhotoThumbnailSource?,
    description: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val image by produceState<ImageBitmap?>(initialValue = null, ref, source) { value = source?.thumbnail(ref) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(THUMBNAIL_CORNER))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = description },
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        }
    }
}
