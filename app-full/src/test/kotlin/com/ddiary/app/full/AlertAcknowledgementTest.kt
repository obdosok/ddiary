package com.ddiary.app.full

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import com.ddiary.insights.AlertKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlertAcknowledgementTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val received = mutableListOf<Pair<AlertKind, Long>>()
    private val acknowledger = AlertAcknowledger { kind, postId -> received += kind to postId }

    @Test
    fun theIntentRoundTripsAndIsExplicit() {
        val intent = AlertAcknowledgement(AlertKind.HIGH, 12L).toIntent(context)

        assertEquals(AlertAcknowledgement(AlertKind.HIGH, 12L), AlertAcknowledgement.from(intent))
        assertEquals(AlertAcknowledgeReceiver::class.java.name, intent.component?.className)
    }

    @Test
    fun anAcknowledgementReachesTheUseCaseAndCancelsTheNotification() {
        manager.notify(alertNotificationId(AlertKind.LOW), Notification.Builder(context, "alert_low").build())
        val intent = AlertAcknowledgement(AlertKind.LOW, 5L).toIntent(context)

        val handled = handleAlertAcknowledgement(intent, acknowledger, manager)

        assertTrue(handled)
        assertEquals(listOf(AlertKind.LOW to 5L), received)
        assertEquals(0, shadowOf(manager).size())
    }

    @Test
    fun aMalformedIntentIsIgnored() {
        assertNull(AlertAcknowledgement.from(Intent()))
        assertNull(AlertAcknowledgement.from(Intent().putExtra("alert_kind", "NOPE").putExtra("alert_post_id", 1L)))
        assertNull(AlertAcknowledgement.from(Intent().putExtra("alert_kind", "LOW").putExtra("alert_post_id", -1L)))

        assertFalse(handleAlertAcknowledgement(Intent(), acknowledger, manager))
        assertTrue(received.isEmpty())
    }
}
