package com.ddiary.app.full

import android.content.Context
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedPreferencesForecastSettingTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @BeforeTest
    fun clearPreferences() {
        context.getSharedPreferences("forecast_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun isOnByDefault() {
        assertTrue(SharedPreferencesForecastSetting(context).enabled.value)
    }

    @Test
    fun theChoiceIsEmittedAndRememberedByANewInstance() {
        val setting = SharedPreferencesForecastSetting(context)

        setting.set(false)

        assertFalse(setting.enabled.value)
        assertFalse(SharedPreferencesForecastSetting(context).enabled.value)
        setting.set(true)
        assertTrue(SharedPreferencesForecastSetting(context).enabled.value)
    }
}
