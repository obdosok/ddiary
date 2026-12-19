package com.ddiary.app.full

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.ddiary.platform.background.BoundedWakeLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BoundedStreamWakeLockTest {
    @Test
    fun theStreamBlockRunsInsideTheServiceHelpersBoundedLock() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lock = BoundedStreamWakeLock(BoundedWakeLock(context))
        var ran = 0

        runBlocking { lock.withLock("stream", 60_000L) { ran++ } }

        assertEquals(1, ran)
    }
}
