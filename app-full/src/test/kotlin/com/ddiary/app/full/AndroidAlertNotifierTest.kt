package com.ddiary.app.full

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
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

    private fun persistentLow(postId: Long, minutes: Int) = AlertCommand.Post(
        kind = AlertKind.LOW,
        params = AlertParams.Threshold(
            current = GlucoseValue.fromMgDl(54.0),
            status = GlucosePlausibilityStatus.OK,
            readingUtcEpochMs = 1_000_000L,
            bound = GlucoseValue.fromMgDl(70.0),
            persistentMinutes = minutes,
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

        assertEquals("alert_low_v2", posted(AlertKind.LOW)?.channelId)
        assertEquals("alert_high_v2", posted(AlertKind.HIGH)?.channelId)
        assertEquals("alert_no_data_v2", posted(AlertKind.NO_DATA)?.channelId)
        assertEquals(3, AlertKind.entries.map(::alertNotificationId).toSet().size)
    }

    @Test
    fun aPostUsesTheMonochromeIconNotTheLauncherIcon() = runBlocking {
        allow()

        notifier().apply(threshold(AlertKind.LOW, 1L))

        val notification = assertNotNull(posted(AlertKind.LOW))
        assertEquals(BackgroundR.drawable.ddiary_ongoing_notification, notification.smallIcon.resId)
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
    fun theDndChannelsExistOnlyAfterAPostWithPolicyAccessAndOnlyForLowAndNoData() = runBlocking {
        allow()
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        val notifier = notifier()
        assertNull(manager.getNotificationChannel("alert_low_v2_dnd"))

        AlertKind.entries.forEach { notifier.apply(command(it, 1L)) }

        assertEquals("alert_low_v2_dnd", posted(AlertKind.LOW)?.channelId)
        assertEquals("alert_no_data_v2_dnd", posted(AlertKind.NO_DATA)?.channelId)
        assertEquals("alert_high_v2", posted(AlertKind.HIGH)?.channelId)
        assertTrue(manager.getNotificationChannel("alert_low_v2_dnd").canBypassDnd())
        assertTrue(manager.getNotificationChannel("alert_no_data_v2_dnd").canBypassDnd())
        assertNull(manager.getNotificationChannel("alert_high_v2_dnd"))
        assertFalse(manager.getNotificationChannel("alert_high_v2").canBypassDnd())
    }

    @Test
    fun theDndChannelFollowsTheVibrationSettingAndKeepsItsSoundConfiguration() = runBlocking {
        allow()
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        vibrationOnly = true
        val notifier = notifier()

        notifier.apply(threshold(AlertKind.LOW, 1L))

        assertEquals("alert_low_vibrate_v2_dnd", posted(AlertKind.LOW)?.channelId)
        val channel = assertNotNull(manager.getNotificationChannel("alert_low_vibrate_v2_dnd"))
        assertNull(channel.sound)
        assertTrue(channel.shouldVibrate())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
    }

    @Test
    fun aPostWithoutPolicyAccessUsesTheNormalChannelAndCreatesNoDndChannel() = runBlocking {
        allow()
        shadowOf(manager).setNotificationPolicyAccessGranted(false)
        val notifier = notifier()

        notifier.apply(threshold(AlertKind.LOW, 1L))

        assertEquals("alert_low_v2", posted(AlertKind.LOW)?.channelId)
        assertNull(manager.getNotificationChannel("alert_low_v2_dnd"))
    }

    @Test
    fun grantingAccessLaterSwitchesTheNextPostToTheDndChannelAndKeepsTheOldChannel() = runBlocking {
        allow()
        shadowOf(manager).setNotificationPolicyAccessGranted(false)
        val notifier = notifier()
        notifier.apply(threshold(AlertKind.LOW, 1L))

        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        notifier.apply(threshold(AlertKind.LOW, 2L))

        assertEquals("alert_low_v2_dnd", posted(AlertKind.LOW)?.channelId)
        assertTrue(manager.getNotificationChannel("alert_low_v2") != null)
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
    fun theLockScreenShowsTheFullAlertWithNoPublicVersion() = runBlocking {
        allow()
        val notifier = notifier()

        AlertKind.entries.forEach { notifier.apply(command(it, 1L)) }

        AlertKind.entries.forEach {
            val notification = assertNotNull(posted(it))
            assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
            assertNull(notification.publicVersion)
            assertNotNull(notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        }
    }

    @Test
    fun thePersistentLowHasItsOwnTitleOnTheLowChannelAndId() = runBlocking {
        allow()

        notifier().apply(persistentLow(2L, minutes = 25))

        val notification = assertNotNull(posted(AlertKind.LOW))
        assertEquals(
            "Glucose below your low bound for 25 min",
            notification.extras.getString(Notification.EXTRA_TITLE),
        )
        assertNotNull(notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertEquals("alert_low_v2", notification.channelId)
    }

    @Test
    fun soundChannelsPlayTheAlarmSoundOnTheAlarmStreamAndVibrateChannelsHaveNoSound() {
        notifier()

        AlertKind.entries.forEach {
            val sound = assertNotNull(manager.getNotificationChannel(alertChannelId(it)))
            assertNotNull(sound.sound)
            assertEquals(AudioAttributes.USAGE_ALARM, sound.audioAttributes?.usage)
            assertTrue(sound.shouldVibrate())
            val vibrate = assertNotNull(manager.getNotificationChannel(alertChannelId(it, vibrationOnly = true)))
            assertNull(vibrate.sound)
            assertEquals(AudioAttributes.USAGE_ALARM, vibrate.audioAttributes?.usage)
            assertTrue(vibrate.shouldVibrate())
        }
    }

    @Test
    fun theSixFormerChannelIdsAreDeleted() {
        val former = AlertKind.entries.flatMap {
            listOf(legacyAlertChannelId(it), legacyAlertChannelId(it, vibrationOnly = true))
        }
        former.forEach {
            manager.createNotificationChannel(NotificationChannel(it, it, NotificationManager.IMPORTANCE_HIGH))
        }
        assertTrue(former.all { manager.getNotificationChannel(it) != null })

        notifier()

        assertTrue(former.all { manager.getNotificationChannel(it) == null })
        assertEquals(6, manager.notificationChannels.count { it.id.endsWith("_v2") })
    }

    @Test
    fun vibrationOnlyPostsToTheVibrateChannelOfEachKindAndSwitchingBackUsesTheSoundChannel() = runBlocking {
        allow()
        val notifier = notifier()
        vibrationOnly = true

        AlertKind.entries.forEach { notifier.apply(command(it, 1L)) }

        assertEquals("alert_low_vibrate_v2", posted(AlertKind.LOW)?.channelId)
        assertEquals("alert_high_vibrate_v2", posted(AlertKind.HIGH)?.channelId)
        assertEquals("alert_no_data_vibrate_v2", posted(AlertKind.NO_DATA)?.channelId)
        AlertKind.entries.forEach {
            val channel = assertNotNull(manager.getNotificationChannel(alertChannelId(it, vibrationOnly = true)))
            assertNull(channel.sound)
            assertTrue(channel.shouldVibrate())
            assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
            assertNotNull(manager.getNotificationChannel(alertChannelId(it))?.sound)
        }

        vibrationOnly = false
        notifier.apply(command(AlertKind.LOW, 2L))

        assertEquals("alert_low_v2", posted(AlertKind.LOW)?.channelId)
        assertEquals(1, shadowOf(manager).allNotifications.count { it.channelId.startsWith("alert_low_v2") })
    }

    @Test
    fun doNotDisturbIsBypassedOnTheVibrateDndChannelsOfLowAndNoDataOnly() = runBlocking {
        allow()
        shadowOf(manager).setNotificationPolicyAccessGranted(true)
        vibrationOnly = true
        val notifier = notifier()

        AlertKind.entries.forEach { notifier.apply(command(it, 1L)) }

        assertTrue(manager.getNotificationChannel("alert_low_vibrate_v2_dnd").canBypassDnd())
        assertTrue(manager.getNotificationChannel("alert_no_data_vibrate_v2_dnd").canBypassDnd())
        assertEquals("alert_high_vibrate_v2", posted(AlertKind.HIGH)?.channelId)
        assertNull(manager.getNotificationChannel("alert_high_vibrate_v2_dnd"))
        assertFalse(manager.getNotificationChannel("alert_high_vibrate_v2").canBypassDnd())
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
