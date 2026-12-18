package com.ddiary.ui.screen.composer

import android.content.ActivityNotFoundException
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** T04.33: the camera's private cache file is cleaned up on a failed launch and swept when stale. */
class MealPhotoCameraFilesTest {
    private fun folder(): File = Files.createTempDirectory("meal-photos").toFile()

    @Test
    fun aSuccessfulLaunchKeepsTheFileAndTheMarker() {
        val dir = folder()
        var pending: String? = null
        var launched: String? = null

        val started = startCameraCapture(dir, { "content://${it.name}" }, { launched = it }, { pending = it })

        assertTrue(started)
        assertEquals(pending, launched)
        assertEquals(1, dir.listFiles()?.size)
    }

    @Test
    fun aMissingCameraDeletesTheFileAndClearsThePendingMarker() {
        val dir = folder()
        var pending: String? = "old"

        val started = startCameraCapture(
            dir,
            { "content://${it.name}" },
            { throw ActivityNotFoundException() },
            { pending = it },
        )

        assertFalse(started)
        assertNull(pending)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun anUnshareableFileIsDeletedToo() {
        val dir = folder()
        var pending: String? = null

        val started = startCameraCapture(dir, { throw IllegalArgumentException("no root") }, { }, { pending = it })

        assertFalse(started)
        assertNull(pending)
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun anUncreatableFolderReportsFailure() {
        val blocker = Files.createTempFile("not-a-folder", "").toFile()

        assertFalse(startCameraCapture(File(blocker, "sub"), { "x" }, { }, { }))
    }

    @Test
    fun sweepDeletesOnlyFilesOlderThanAnHour() {
        val dir = folder()
        val now = 10_000_000_000L
        val stale = File(dir, "stale.jpg").apply { createNewFile(); setLastModified(now - STALE_CAMERA_FILE_MS - 1) }
        val fresh = File(dir, "fresh.jpg").apply { createNewFile(); setLastModified(now - 1000) }

        sweepStaleCameraFiles(dir, now)

        assertFalse(stale.exists())
        assertTrue(fresh.exists())
        sweepStaleCameraFiles(File(dir, "missing"), now)
    }
}
