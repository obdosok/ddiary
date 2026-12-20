package com.ddiary.app.full

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind
import com.ddiary.insights.AlertParams
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Before Android 13 there is no notification permission to ask for, so alerts post without one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = Application::class)
class AlertNotifierBeforeNotificationPermissionTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun anAlertPostsWithoutAPermissionGrant() = runBlocking {
        val command = AlertCommand.Post(
            kind = AlertKind.NO_DATA,
            params = AlertParams.NoData(lastReadingUtcEpochMs = 1_000_000L, minutesWithoutData = 20L),
            postId = 1L,
        )

        AndroidAlertNotifier(context, RecordingAlertLog().failures) { DisplayUnit.MG_DL }.apply(command)

        val manager = context.getSystemService(NotificationManager::class.java)
        assertNotNull(shadowOf(manager).getNotification(alertNotificationId(AlertKind.NO_DATA)))
        Unit
    }
}
