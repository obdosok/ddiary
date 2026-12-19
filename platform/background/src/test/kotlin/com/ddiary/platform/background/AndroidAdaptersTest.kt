package com.ddiary.platform.background

import android.app.AlarmManager
import android.content.Intent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowPowerManager
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidAdaptersTest {
    private val app = RuntimeEnvironment.getApplication()
    private val alarmManager = app.getSystemService(AlarmManager::class.java)
    private val scheduler = AndroidAlarmScheduler(app)

    @Test
    fun exactAlarmIsUsedWhenPermittedAndTargetsTheTickReceiver() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertTrue(scheduler.canScheduleExact())
        scheduler.schedule(TickPlan(5_000_000L, exact = true))

        val alarm = shadowOf(alarmManager).peekNextScheduledAlarm()
        assertNotNull(alarm)
        assertEquals(AlarmManager.RTC_WAKEUP, alarm.type)
        assertEquals(5_000_000L, alarm.triggerAtMs)
        assertTrue(alarm.allowWhileIdle)
        val intent = shadowOf(alarm.operation).savedIntent
        assertEquals(TickReceiver::class.java.name, intent.component?.className)
    }

    @Test
    fun withoutThePermissionTheInexactCallIsUsedAndNothingThrows() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertFalse(scheduler.canScheduleExact())
        scheduler.schedule(TickPlan(6_000_000L, exact = false))

        assertEquals(6_000_000L, shadowOf(alarmManager).peekNextScheduledAlarm()?.triggerAtMs)
    }

    @Test
    fun rearmingReplacesTheOneShotAlarmAndCancelRemovesIt() {
        scheduler.schedule(TickPlan(1_000L, exact = true))
        scheduler.schedule(TickPlan(2_000L, exact = true))
        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)

        scheduler.cancel()
        assertNull(shadowOf(alarmManager).peekNextScheduledAlarm())
    }

    @Test
    fun wakeLockIsHeldThenReleased() {
        val handle = AndroidWakeLockSource(app).acquire("step", 60_000L)
        val lock = ShadowPowerManager.getLatestWakeLock()
        assertTrue(lock.isHeld)

        handle.release()
        assertFalse(lock.isHeld)
    }

    @Test
    fun channelIsSilentAndNotificationIsOngoingAndOnlyAlertsOnce() {
        val notifications = OngoingNotifications(app, "Background updates")
        notifications.ensureChannel()
        val manager = app.getSystemService(android.app.NotificationManager::class.java)
        val channel = manager.getNotificationChannel(OngoingNotifications.CHANNEL_ID)

        assertEquals(android.app.NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
        assertNull(channel.sound)
        assertFalse(channel.shouldVibrate())
        assertFalse(channel.canShowBadge())

        val built = notifications.build(OngoingNotification("5.6", "12:05", true, "ddiary"))
        assertTrue(built.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(built.flags and android.app.Notification.FLAG_ONLY_ALERT_ONCE != 0)
    }

    @Test
    fun notificationAndItsPublicVersionHaveAValidSmallIconWhenTheAppHasNoIcon() {
        // An app without android:icon gives applicationInfo.icon == 0, which the system rejects in startForeground.
        app.applicationInfo.icon = 0
        val notifications = OngoingNotifications(app, "Background updates")
        val built = notifications.build(OngoingNotification("5.6", "12:05", false, "ddiary · background updates"))

        assertEquals(R.drawable.ddiary_ongoing_notification, built.smallIcon.resId)
        assertEquals(R.drawable.ddiary_ongoing_notification, built.publicVersion.smallIcon.resId)
    }

    @Test
    fun hiddenLockScreenCarriesAPublicVersionWithoutTheValue() {
        val notifications = OngoingNotifications(app, "Background updates")
        val built = notifications.build(OngoingNotification("5.6", "12:05", false, "ddiary · background updates"))

        assertEquals(android.app.Notification.VISIBILITY_PRIVATE, built.visibility)
        val public = built.publicVersion
        assertNotNull(public)
        assertEquals("ddiary · background updates", public.extras.getCharSequence(android.app.Notification.EXTRA_TITLE))
        assertNull(public.extras.getCharSequence(android.app.Notification.EXTRA_TEXT))
    }

    @Test
    fun visibleLockScreenHasNoPublicVersion() {
        val built = OngoingNotifications(app, "Background updates")
            .build(OngoingNotification("5.6", "12:05", true, "ddiary · background updates"))

        assertEquals(android.app.Notification.VISIBILITY_PUBLIC, built.visibility)
        assertNull(built.publicVersion)
    }

    @Test
    fun serviceStartsForegroundStickyAndStopCancelsTheAlarm() {
        val job = FakeJob()
        Background.install(testSetup(listOf(job)))
        val controller = org.robolectric.Robolectric.buildService(
            BackgroundService::class.java,
            Intent(app, BackgroundService::class.java),
        )
        val service = controller.create().get()

        assertEquals(android.app.Service.START_STICKY, service.onStartCommand(null, 0, 1))
        assertNotNull(shadowOf(service).lastForegroundNotification)
        assertNotNull(shadowOf(app.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm())

        controller.destroy()
        assertNull(shadowOf(app.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm())
    }
}
