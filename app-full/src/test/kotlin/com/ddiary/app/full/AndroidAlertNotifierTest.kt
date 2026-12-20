package com.ddiary.app.full

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import com.ddiary.common.Severity
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind
import com.ddiary.insights.AlertParams
import com.ddiary.platform.background.R as BackgroundR
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// The real application creates the channels at startup, and a channel keeps its first settings.
@Config(sdk = [36], application = Application::class)
class AndroidAlertNotifierTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var unit = DisplayUnit.MG_DL
    private var vibrationOnly = false
    private val log = RecordingAlertLog()

    private fun notifier() = AndroidAlertNotifier(context, log.failures, { vibrationOnly }) { unit }

    private fun command(kind: AlertKind, postId: Long): AlertCommand.Post =
        if (kind == AlertKind.NO_DATA) noData(postId) else threshold(kind, postId)

    private fun threshold(kind: AlertKind, postId: Long) = AlertCommand.Post(
        kind = kind,
        params = AlertParams.Threshold(
            current = GlucoseValue.fromMgDl(54.0),
            status = GlucosePlausibilityStatus.OK,
            readingUtcEpochMs = 1_000_000L,
            bound = GlucoseValue.fromMgDl(70.0),
        ),
        postId = postId,
    )

    private fun noData(postId: Long) = AlertCommand.Post(
        kind = AlertKind.NO_DATA,
        params = AlertParams.NoData(lastReadingUtcEpochMs = 1_000_000L, minutesWithoutData = 25L),
        postId = postId,
    )

    private fun posted(kind: AlertKind): Notification? =
        shadowOf(manager).getNotification(alertNotificationId(kind))

    private fun allow() =
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun aPostUsesTheChannelAndTheNotificationIdOfItsKind() = runBlocking {
        allow()
        val notifier = notifier()

        notifier.apply(threshold(AlertKind.LOW, 1L))
        notifier.apply(threshold(AlertKind.HIGH, 2L))
        notifier.apply(noData(3L))

        assertEquals("alert_low", posted(AlertKind.LOW)?.channelId)
        assertEquals("alert_high", posted(AlertKind.HIGH)?.channelId)
        assertEquals("alert_no_data", posted(AlertKind.NO_DATA)?.channelId)
        assertEquals(3, AlertKind.entries.map(::alertNotificationId).toSet().size)
    }

    @Test
    fun aPostUsesTheMonochromeIconNotTheLauncherIcon() = runBlocking {
        allow()

        notifier().apply(threshold(AlertKind.LOW, 1L))

        val notification = assertNotNull(posted(AlertKind.LOW))
        assertEquals(BackgroundR.drawable.ddiary_ongoing_notification, notification.smallIcon.resId)
        assertEquals(BackgroundR.drawable.ddiary_ongoing_notification, notification.publicVersion?.smallIcon?.resId)
    }

    @Test
    fun theOkActionAndTheDismissalOfEveryKindHaveDistinctRequestCodes() = runBlocking {
        allow()
        val notifier = notifier()
        AlertKind.entries.forEachIndexed { index, kind -> notifier.apply(command(kind, index + 1L)) }

        val codes = AlertKind.entries.flatMap { kind ->
            val notification = assertNotNull(posted(kind))
            listOf(
                shadowOf(notification.actions.single().actionIntent).requestCode,
                shadowOf(notification.deleteIntent).requestCode,
            )
        }

        assertEquals(AlertKind.entries.size * 2, codes.toSet().size, "request codes: $codes")
    }

    @Test
    fun theTextShowsTheValueInTheGlobalUnitAndNoDoseWording() = runBlocking {
        allow()
        val notifier = notifier()

        notifier.apply(threshold(AlertKind.LOW, 1L))
        val mgDl = posted(AlertKind.LOW)?.extras?.getString(Notification.EXTRA_TEXT).orEmpty()
        unit = DisplayUnit.MMOL_L
        notifier.apply(threshold(AlertKind.LOW, 2L))
        val mmol = posted(AlertKind.LOW)?.extras?.getString(Notification.EXTRA_TEXT).orEmpty()

        assertTrue("54" in mgDl && "mg/dL" in mgDl, mgDl)
        assertTrue("3" in mmol && "mmol/L" in mmol, mmol)
        assertEquals("Glucose below your low bound", posted(AlertKind.LOW)?.extras?.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun theNoDataAlertNamesTheMinutesWithoutData() = runBlocking {
        allow()

        notifier().apply(noData(1L))

        assertEquals(
            "No glucose data for 25 min",
            posted(AlertKind.NO_DATA)?.extras?.getString(Notification.EXTRA_TITLE),
        )
    }

    @Test
    fun aRepeatPostReplacesTheNotificationWithoutSilencingIt() = runBlocking {
        allow()
        val notifier = notifier()

        notifier.apply(threshold(AlertKind.LOW, 1L))
        notifier.apply(threshold(AlertKind.LOW, 2L))

        val notification = assertNotNull(posted(AlertKind.LOW))
        assertEquals(1, shadowOf(manager).size())
        assertEquals(0, notification.flags and Notification.FLAG_ONLY_ALERT_ONCE)
        assertEquals(
            AlertAcknowledgement(AlertKind.LOW, 2L),
            AlertAcknowledgement.from(shadowOf(notification.actions.single().actionIntent).savedIntent),
        )
    }

    @Test
    fun clearCancelsOnlyItsKind() = runBlocking {
        allow()
        val notifier = notifier()
        notifier.apply(threshold(AlertKind.LOW, 1L))
        notifier.apply(threshold(AlertKind.HIGH, 2L))

        notifier.apply(AlertCommand.Clear(AlertKind.LOW))

        assertNull(posted(AlertKind.LOW))
        assertTrue(posted(AlertKind.HIGH) != null)
    }

    @Test
    fun theOkActionAndTheDismissalCarryTheKindAndThePostId() = runBlocking {
        allow()

        notifier().apply(noData(7L))

        val notification = assertNotNull(posted(AlertKind.NO_DATA))
        val expected = AlertAcknowledgement(AlertKind.NO_DATA, 7L)
        assertEquals("OK", notification.actions.single().title.toString())
        val action = shadowOf(notification.actions.single().actionIntent).savedIntent
        assertEquals(expected, AlertAcknowledgement.from(action))
        assertEquals(expected, AlertAcknowledgement.from(shadowOf(notification.deleteIntent).savedIntent))
        assertEquals(Notification.CATEGORY_ALARM, notification.category)
    }

    @Test
    fun theHighAlertIsNotAnAlarmCategory() = runBlocking {
        allow()

        notifier().apply(threshold(AlertKind.HIGH, 1L))

        assertNotEquals(Notification.CATEGORY_ALARM, posted(AlertKind.HIGH)?.category)
    }

    @Test
    fun nothingIsPostedWithoutTheNotificationPermission() = runBlocking {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifier().apply(threshold(AlertKind.LOW, 1L))

        assertNull(posted(AlertKind.LOW))
        val record = synchronized(log.records) { log.records.single() }
        assertEquals("alerts.post_skipped_no_permission", record.eventCode.value)
        assertEquals(Severity.WARN, record.severity)
        assertNull(record.error)
        assertEquals("trace-1", record.traceId.value)
    }

    @Test
    fun aMismatchedKindAndParametersFailWithoutPosting() {
        allow()

        assertFailsWith<IllegalArgumentException> {
            runBlocking { notifier().apply(threshold(AlertKind.NO_DATA, 1L)) }
        }
        assertNull(posted(AlertKind.NO_DATA))
    }

    @Test
    fun doNotDisturbIsBypassedOnlyOnLowAndNoDataWithPolicyAccess() {
        shadowOf(manager).setNotificationPolicyAccessGranted(true)

        notifier()

        assertTrue(manager.getNotificationChannel("alert_low").canBypassDnd())
        assertTrue(manager.getNotificationChannel("alert_no_data").canBypassDnd())
        assertFalse(manager.getNotificationChannel("alert_high").canBypassDnd())
    }

    @Test
    fun noChannelBypassesDoNotDisturbWithoutPolicyAccess() {
        shadowOf(manager).setNotificationPolicyAccessGranted(false)

        notifier()

        AlertKind.entries.forEach {
            val channel = assertNotNull(manager.getNotificationChannel(alertChannelId(it)))
            assertFalse(channel.canBypassDnd())
            assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        }
    }

    @Test
    fun thePublicVersionHasOnlyTheNeutralTitleAndNoAlertText() = runBlocking {
        allow()
        val notifier = notifier()

        AlertKind.entries.forEach { notifier.apply(command(it, 1L)) }

        AlertKind.entries.forEach {
            val notification = assertNotNull(posted(it))
            assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
            val public = assertNotNull(notification.publicVersion)
            assertEquals("ddiary: alert", public.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            assertNull(public.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertEquals(BackgroundR.drawable.ddiary_ongoing_notification, public.smallIcon?.resId)
        }
    }

    @Test
    fun vibrationOnlyPostsToTheVibrateChannelOfEachKindAndSwitchingBackUsesTheSoundChannel() = runBlocking {
        allow()
        val notifier = notifier()
        vibrationOnly = true

        AlertKind.entries.forEach { notifier.apply(command(it, 1L)) }

        assertEquals("alert_low_vibrate", posted(AlertKind.LOW)?.channelId)
        assertEquals("alert_high_vibrate", posted(AlertKind.HIGH)?.channelId)
        assertEquals("alert_no_data_vibrate", posted(AlertKind.NO_DATA)?.channelId)
        AlertKind.entries.forEach {
            val channel = assertNotNull(manager.getNotificationChannel(alertChannelId(it, vibrationOnly = true)))
            assertNull(channel.sound)
            assertTrue(channel.shouldVibrate())
            assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
            assertNotNull(manager.getNotificationChannel(alertChannelId(it))?.sound)
        }

        vibrationOnly = false
        notifier.apply(command(AlertKind.LOW, 2L))

        assertEquals("alert_low", posted(AlertKind.LOW)?.channelId)
        assertEquals(1, shadowOf(manager).allNotifications.count { it.channelId.startsWith("alert_low") })
    }

    @Test
    fun doNotDisturbIsBypassedOnTheVibrateChannelsOfLowAndNoDataWithPolicyAccess() {
        shadowOf(manager).setNotificationPolicyAccessGranted(true)

        notifier()

        assertTrue(manager.getNotificationChannel("alert_low_vibrate").canBypassDnd())
        assertTrue(manager.getNotificationChannel("alert_no_data_vibrate").canBypassDnd())
        assertFalse(manager.getNotificationChannel("alert_high_vibrate").canBypassDnd())
    }

    @Test
    fun noVibrateChannelBypassesDoNotDisturbWithoutPolicyAccess() {
        shadowOf(manager).setNotificationPolicyAccessGranted(false)

        notifier()

        AlertKind.entries.forEach {
            assertFalse(manager.getNotificationChannel(alertChannelId(it, vibrationOnly = true)).canBypassDnd())
        }
    }
}
