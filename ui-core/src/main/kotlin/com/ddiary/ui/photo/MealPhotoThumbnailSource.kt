package com.ddiary.ui.photo

import androidx.compose.ui.graphics.ImageBitmap
import com.ddiary.diary.PhotoRef

/** Small previews of stored meal photos for the form and History; `null` while missing or unreadable. */
fun interface MealPhotoThumbnailSource {
    suspend fun thumbnail(ref: PhotoRef): ImageBitmap?
}
