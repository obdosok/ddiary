package com.ddiary.ui.screen.composer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ddiary.diary.MAX_MEAL_PHOTOS
import com.ddiary.diary.PhotoRef
import com.ddiary.ui.R
import com.ddiary.ui.photo.photoThumbnail
import com.ddiary.ui.theme.DdiaryDimensions
import com.ddiary.ui.theme.DdiaryTypography

private val THUMBNAIL_SIZE = 72.dp
private val CAMERA_GLYPH_WIDTH = 22.dp
private val CAMERA_GLYPH_HEIGHT = 16.dp
private val CAMERA_STROKE = 2.dp
private val CAMERA_CORNER = 4.dp
private val REMOVE_DISC = 24.dp
private val REMOVE_GLYPH = 10.dp
private const val REMOVE_SCRIM_ALPHA = 0.6f
private const val LENS_RADIUS_SHARE = 0.28f

/**
 * The camera button next to the meal field: a tap opens the system camera, a long press (or the "Gallery" action for
 * screen readers) opens the menu with Camera and Gallery.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun mealPhotoButton(launcher: MealPhotoLauncher, enabled: Boolean) {
    var menu by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.ai_quick_camera)
    val galleryLabel = stringResource(R.string.ai_photo_gallery)
    Box {
        Box(
            modifier = Modifier
                .size(DdiaryDimensions.minTouchTarget)
                .semantics {
                    contentDescription = label
                    customActions = listOf(CustomAccessibilityAction(galleryLabel) { launcher.gallery(); true })
                }
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClick = launcher.camera,
                    onLongClick = { menu = true },
                ),
            contentAlignment = Alignment.Center,
        ) {
            cameraGlyph(enabled)
        }
        photoMenu(menu, { menu = false }, launcher)
    }
}

@Composable
private fun photoMenu(open: Boolean, onDismiss: () -> Unit, launcher: MealPhotoLauncher) {
    DropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ai_photo_camera)) },
            onClick = {
                onDismiss()
                launcher.camera()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ai_photo_gallery)) },
            onClick = {
                onDismiss()
                launcher.gallery()
            },
        )
    }
}

@Composable
private fun cameraGlyph(enabled: Boolean) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DISABLED_ALPHA)
    Canvas(modifier = Modifier.size(CAMERA_GLYPH_WIDTH, CAMERA_GLYPH_HEIGHT)) {
        val stroke = CAMERA_STROKE.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(CAMERA_CORNER.toPx()),
            style = Stroke(width = stroke),
        )
        drawCircle(color = color, radius = size.height * LENS_RADIUS_SHARE, style = Stroke(width = stroke))
    }
}

private const val DISABLED_ALPHA = 0.38f

/** The photos at the head of the "Added" block: thumbnails in capture order and "Add photo n/3" (D187). */
@Composable
internal fun mealPhotoRows(state: MealFormUiState, controller: MealFormController, launcher: MealPhotoLauncher?) {
    val enabled = state.canChangePhotos()
    groupRow {
        Row(horizontalArrangement = Arrangement.spacedBy(DdiaryDimensions.space2), modifier = Modifier.weight(1f)) {
            state.photos.forEachIndexed { index, ref ->
                photoTile(ref, index, enabled, controller)
            }
        }
        if (launcher != null && state.photos.size < MAX_MEAL_PHOTOS) {
            addPhotoButton(state.photos.size, enabled, launcher)
        }
    }
    groupDivider()
}

@Composable
private fun photoTile(ref: PhotoRef, index: Int, enabled: Boolean, controller: MealFormController) {
    Box {
        photoThumbnail(
            ref = ref,
            source = controller.environment.photos?.thumbnails,
            description = stringResource(R.string.ai_photo_thumb, index + 1),
            size = THUMBNAIL_SIZE,
        )
        val remove = stringResource(R.string.ai_remove_photo)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(DdiaryDimensions.minTouchTarget)
                .semantics { contentDescription = remove }
                .combinedClickable(enabled = enabled, role = Role.Button, onClick = { controller.onPhotoRemoved(ref) }),
            contentAlignment = Alignment.TopEnd,
        ) {
            Box(
                modifier = Modifier
                    .padding(DdiaryDimensions.space1)
                    .size(REMOVE_DISC)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = REMOVE_SCRIM_ALPHA), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                crossGlyph(extent = REMOVE_GLYPH, color = MaterialTheme.colorScheme.surface)
            }
        }
    }
}

@Composable
private fun addPhotoButton(count: Int, enabled: Boolean, launcher: MealPhotoLauncher) {
    var menu by rememberSaveable { mutableStateOf(false) }
    val typography = DdiaryTypography.from(MaterialTheme.typography)
    Box {
        TextButton(
            onClick = { menu = true },
            enabled = enabled,
            modifier = Modifier.heightIn(min = DdiaryDimensions.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.ai_add_photo, count + 1, MAX_MEAL_PHOTOS), style = typography.label)
        }
        photoMenu(menu, { menu = false }, launcher)
    }
}
