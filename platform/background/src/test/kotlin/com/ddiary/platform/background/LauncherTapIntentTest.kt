package com.ddiary.platform.background

import android.content.ComponentName
import android.content.Intent
import org.robolectric.RuntimeEnvironment
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherTapIntentTest {
    private val app = RuntimeEnvironment.getApplication()
    private val launcher = ComponentName(app.packageName, "com.ddiary.MainActivity")

    private fun registerLauncher() {
        val root = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(launcher)
        shadowOf(app.packageManager).addActivityIfNotPresent(launcher)
        shadowOf(app.packageManager).addIntentFilterForActivity(
            launcher,
            android.content.IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )
        assertNotNull(root.component)
    }

    private fun assertLauncherShaped(intent: Intent) {
        val rootIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(launcher)
        assertTrue(intent.filterEquals(rootIntent))
        assertNull(intent.`package`)
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        assertEquals(flags, intent.flags)
    }

    @Test
    fun tapIntentIsTheLaunchersRootIntent() {
        registerLauncher()
        assertLauncherShaped(assertNotNull(launcherTapIntent(app)))
    }

    @Test
    fun notificationTapOpensTheLauncherIntent() {
        registerLauncher()
        val notification = OngoingNotifications(app, "Background updates")
            .build(OngoingNotification("t", "x", showOnLockScreen = true, publicTitle = "p"))
        val saved = shadowOf(assertNotNull(notification.contentIntent)).savedIntent
        assertLauncherShaped(saved)
    }
}
