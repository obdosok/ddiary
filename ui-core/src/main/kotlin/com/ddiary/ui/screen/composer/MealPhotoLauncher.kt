package com.ddiary.ui.screen.composer

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.photo.PhotoSource
import java.io.File
import java.io.IOException

/** Opens the system camera or the system photo picker; no camera permission is needed (UI spec 0003 section 9). */
internal class MealPhotoLauncher(val camera: () -> Unit, val gallery: () -> Unit)

/**
 * The camera writes into a private cache file shared through the app's `FileProvider`; the picker returns a content
 * URI. Either way the controller receives a [PhotoSource] and nothing is read here.
 */
@Composable
internal fun rememberMealPhotoLauncher(controller: MealFormController): MealPhotoLauncher {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = pending
        pending = null
        if (uri != null) {
            val source = PhotoSource(uri, temporary = true)
            if (taken) controller.onPhotoPicked(source) else controller.onPhotoDiscarded(source)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) controller.onPhotoPicked(PhotoSource(uri.toString(), temporary = false))
    }
    return remember(takePicture, picker, context) {
        MealPhotoLauncher(
            camera = {
                val uri = newCameraUri(context)
                if (uri == null) {
                    controller.onPhotoUnavailable()
                } else {
                    pending = uri.toString()
                    launchOrReport(controller) { takePicture.launch(uri) }
                }
            },
            gallery = {
                val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                launchOrReport(controller) { picker.launch(request) }
            },
        )
    }
}

private fun launchOrReport(controller: MealFormController, launch: () -> Unit) {
    try {
        launch()
    } catch (_: ActivityNotFoundException) {
        controller.onPhotoUnavailable()
    }
}

private fun newCameraUri(context: Context): Uri? = try {
    val folder = File(context.cacheDir, MealPhotoSupport.CACHE_FOLDER).apply { mkdirs() }
    val file = File.createTempFile("capture", ".jpg", folder)
    FileProvider.getUriForFile(context, context.packageName + MealPhotoSupport.FILE_AUTHORITY_SUFFIX, file)
} catch (_: IOException) {
    null
}
