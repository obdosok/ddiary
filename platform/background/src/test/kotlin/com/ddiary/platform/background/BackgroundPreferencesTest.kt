package com.ddiary.platform.background

import android.content.Context
import org.robolectric.RuntimeEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
    fun watchServerIsOffOnTheDefaultPortAndPersistsChanges() = runTest {
        val prefs = BackgroundPreferences.create(context)
        assertFalse(prefs.watchServerEnabled)
        assertEquals(29863, prefs.watchServerPort)
        assertNull(prefs.watchServerPortUpdates.first())

        prefs.watchServerPort = 17580
        prefs.watchServerEnabled = true

        val reopened = BackgroundPreferences.create(context)
        assertTrue(reopened.watchServerEnabled)
        assertEquals(17580, reopened.watchServerPortUpdates.first())
    }

    @Test
    fun watchServerPortFlowEmitsEachChangeAndNullWhenSwitchedOff() = runTest {
        val prefs = BackgroundPreferences.create(context)
        val seen = mutableListOf<Int?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { prefs.watchServerPortUpdates.toList(seen) }
        prefs.watchServerEnabled = true
        prefs.watchServerPort = 30000
        prefs.watchServerEnabled = false
        job.cancel()
        assertEquals(listOf(null, 29863, 30000, null), seen)
    }

    @Test
    fun watchServerPortOutsideTheAllowedRangeIsRefused() {
        val prefs = BackgroundPreferences.create(context)
        assertFailsWith<IllegalArgumentException> { prefs.watchServerPort = 1023 }
        assertFailsWith<IllegalArgumentException> { prefs.watchServerPort = 65536 }
        assertEquals(29863, prefs.watchServerPort)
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
