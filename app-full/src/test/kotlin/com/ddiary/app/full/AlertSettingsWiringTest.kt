package com.ddiary.app.full

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.full.settings.AlertSystemStatus
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AlertSettingsWiringTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val application = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val notifications = application.getSystemService(NotificationManager::class.java)
    private val background = FakeBackgroundSystem()
    private val system = AndroidAlertSettingsSystem(application, background)
    private val store = InMemoryLevelBSettingsStore()
    private val fakeSystem = FakeAlertSettingsSystem()
    private lateinit var host: AlertSettingsHost

    @Test
    fun theStatusReadsNotificationsBackgroundUpdatesAndPolicyAccess() {
        shadowOf(notifications).setNotificationsEnabled(false)
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
        background.serviceOn = false

        assertEquals(
            AlertSystemStatus(notificationsOff = true, backgroundUpdatesOff = true, dndAllowed = true),
            system.read(),
        )

        shadowOf(notifications).setNotificationsEnabled(true)
        shadowOf(notifications).setNotificationPolicyAccessGranted(false)
        background.serviceOn = true
        assertEquals(AlertSystemStatus(), system.read())
    }

    @Test
    fun theDndRowOpensTheNotificationPolicyAccessScreen() {
        system.openDndAccessSettings()

        val started = shadowOf(application).nextStartedActivity
        assertEquals(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, started.action)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun theNotificationBannerOpensTheBackgroundSettingsPort() {
        system.openNotificationSettings()

        assertEquals(1, background.notificationSettingsOpened)
    }

    @Test
    fun turningOnBackgroundUpdatesStartsTheServiceThroughTheSharedSetting() {
        background.serviceOn = false

        system.turnOnBackgroundUpdates()

        assertTrue(background.serviceOn)
    }

    @Test
    fun aChangeOnTheScreenReachesTheStore() {
        showOverlay()

        composeRule.onNodeWithText("High alert").performClick()
        composeRule.waitForIdle()

        assertTrue(store.savedAlerts.last().highEnabled)
        assertTrue(store.savedAlerts.last().lowEnabled)
    }

    @Test
    fun theBannersShowTheSystemStatusAndTheirButtonsReachTheSystem() {
        fakeSystem.status = AlertSystemStatus(notificationsOff = true, backgroundUpdatesOff = true)
        showOverlay()

        composeRule.onNodeWithText("Alerts need Background updates").assertExists()
        composeRule.onNodeWithText("Turn on").performClick()
        composeRule.waitForIdle()

        assertEquals(1, fakeSystem.backgroundTurnedOn)
        composeRule.onNodeWithText("Alerts need Background updates").assertDoesNotExist()
        composeRule.onNodeWithText("Notifications are off for ddiary, so alerts can't be shown").assertExists()
    }

    @Test
    fun theDndRowOpensTheSystemScreenThroughThePort() {
        showOverlay()

        composeRule.onNodeWithText("Open settings").performScrollTo().performClick()

        assertEquals(1, fakeSystem.dndSettingsOpened)
    }

    @Test
    fun theBackButtonClosesTheOverlay() {
        showOverlay()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitForIdle()

        assertFalse(host.open.value)
    }

    private fun showOverlay() {
        val host = alertSettingsHost(
            idGenerator = object : IdGenerator {
                override fun nextId(): String = "00000000-0000-4000-8000-000000000001"
            },
            clock = object : Clock {
                override fun nowUtcEpochMs(): Long = 0L

                override fun currentUtcOffsetSeconds(): Int = 0
            },
            logger = object : Logger {
                override fun log(record: LogRecord) = Unit
            },
            store = store,
            system = fakeSystem,
        )
        host.open.value = true
        this.host = host
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { alertSettingsOverlay(host, DisplayUnit.MG_DL) }
        }
        composeRule.waitForIdle()
    }
}
