package com.ddiary.ui.screen.composer

import android.content.ActivityNotFoundException
import java.io.File
import java.io.IOException

/** A raw camera file nobody claimed (process death, sheet gone) keeps its EXIF location, so it is swept after this. */
internal const val STALE_CAMERA_FILE_MS = 60L * 60L * 1000L

/**
 * Creates the camera's private cache file, records it as pending and launches the camera. On any failure the file is
 * deleted and the pending marker cleared, and `false` is returned.
 */
internal fun startCameraCapture(
    folder: File,
    uriFor: (File) -> String,
    launch: (String) -> Unit,
    setPending: (String?) -> Unit,
): Boolean {
    // One empty temp file, so it stays on the click's thread rather than adding a dispatcher hop before the camera.
    val file = try {
        folder.mkdirs()
        File.createTempFile("capture", ".jpg", folder)
    } catch (_: IOException) {
        return false
    }
    val started = try {
        val uri = uriFor(file)
        setPending(uri)
        launch(uri)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
    if (!started) {
        setPending(null)
        file.delete()
    }
    return started
}

/** Deletes camera files older than [STALE_CAMERA_FILE_MS]; a recent one may belong to a camera still open. */
internal fun sweepStaleCameraFiles(folder: File, nowMs: Long) {
    folder.listFiles()?.forEach { file ->
        if (file.isFile && nowMs - file.lastModified() > STALE_CAMERA_FILE_MS) file.delete()
    }
}
