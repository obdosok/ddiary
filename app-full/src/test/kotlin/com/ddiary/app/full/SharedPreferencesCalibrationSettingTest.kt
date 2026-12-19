package com.ddiary.app.full

import android.content.Context
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedPreferencesCalibrationSettingTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val preferences = context.getSharedPreferences("calibration_settings", Context.MODE_PRIVATE)

    @BeforeTest
    fun clearPreferences() {
        preferences.edit().clear().commit()
    }

    @Test
    fun isOnByDefault() = runBlocking {
        assertTrue(SharedPreferencesCalibrationSetting(context).observeEnabled().first())
    }

    @Test
    fun setPersistsAndEmitsAndSurvivesANewInstance() = runBlocking {
        val setting = SharedPreferencesCalibrationSetting(context)

        setting.set(false)

        assertFalse(setting.observeEnabled().first())
        assertFalse(SharedPreferencesCalibrationSetting(context).observeEnabled().first())
        setting.set(true)
        assertTrue(SharedPreferencesCalibrationSetting(context).observeEnabled().first())
        assertEquals(true, preferences.getBoolean("enabled", false))
    }
}
