package com.ddiary.platform.background

import android.content.Context
import org.robolectric.RuntimeEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackgroundPreferencesTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun bothSettingsDefaultToOn() = runTest {
        val prefs = BackgroundPreferences.create(context)

        assertTrue(prefs.isEnabled)
        assertTrue(prefs.showOnLockScreen)
        assertTrue(prefs.showOnLockScreenUpdates.first())
    }

    @Test
    fun changesPersistAndTheLockScreenFlowFollows() = runTest {
        val prefs = BackgroundPreferences.create(context)
        prefs.isEnabled = false
        prefs.showOnLockScreen = false

        val reopened = BackgroundPreferences.create(context)
        assertFalse(reopened.isEnabled)
        assertEquals(false, reopened.showOnLockScreenUpdates.first())
        assertFalse(prefs.showOnLockScreenUpdates.first())
    }

    @Test
    fun setupCardHiddenDayPersistsAndCanBeCleared() {
        val prefs = BackgroundPreferences.create(context)
        assertNull(prefs.setupCardHiddenOnDay)

        prefs.setupCardHiddenOnDay = 20_807L
        assertEquals(20_807L, BackgroundPreferences.create(context).setupCardHiddenOnDay)

        prefs.setupCardHiddenOnDay = null
        assertNull(BackgroundPreferences.create(context).setupCardHiddenOnDay)
    }
}
