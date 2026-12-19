package com.ddiary.ui.screen.composer

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Opens the system camera or the system photo picker; no camera permission is needed (UI spec 0003 section 9).
 * [label] opens the camera for a nutrition table photo, whose result goes to label mode (T04.34).
 */
internal class MealPhotoLauncher(val camera: () -> Unit, val gallery: () -> Unit, val label: () -> Unit)

/**
 * The camera writes into a private cache file shared through the app's `FileProvider`; the picker returns a content
 * URI. Either way the controller receives a [PhotoSource] and nothing is read here.
 */
@Composable
internal fun rememberMealPhotoLauncher(controller: MealFormController): MealPhotoLauncher {
    val context = LocalContext.current
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingLabel by rememberSaveable { mutableStateOf(false) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = pending
        pending = null
        if (uri != null) {
            val source = PhotoSource(uri, temporary = true)
            when {
                !taken -> controller.onPhotoDiscarded(source)
                pendingLabel -> controller.onLabelPhotoPicked(source)
                else -> controller.onPhotoPicked(source)
            }
        }
    }
    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, MealPhotoSupport.CACHE_FOLDER)
            sweepStaleCameraFiles(folder, controller.environment.time.nowUtcEpochMs())
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) controller.onPhotoPicked(PhotoSource(uri.toString(), temporary = false))
    }
    return remember(takePicture, picker, context) {
        val openCamera = { forLabel: Boolean ->
            val folder = File(context.cacheDir, MealPhotoSupport.CACHE_FOLDER)
            val authority = context.packageName + MealPhotoSupport.FILE_AUTHORITY_SUFFIX
            pendingLabel = forLabel
            val started = startCameraCapture(
                folder = folder,
                uriFor = { FileProvider.getUriForFile(context, authority, it).toString() },
                launch = { takePicture.launch(Uri.parse(it)) },
                setPending = { pending = it },
            )
            if (!started) controller.onPhotoUnavailable()
        }
        MealPhotoLauncher(
            camera = { openCamera(false) },
            gallery = {
                val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                launchOrReport(controller) { picker.launch(request) }
            },
            label = { openCamera(true) },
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
