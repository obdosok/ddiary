package com.ddiary.app.full

import android.content.Context
import android.content.SharedPreferences
import android.os.Looper
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.TargetRange
import java.lang.reflect.Proxy
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedPreferencesLevelBSettingsStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val preferences = context.getSharedPreferences("level_b_settings", Context.MODE_PRIVATE)
    private val store = SharedPreferencesLevelBSettingsStore(context)

    @BeforeTest
    fun clearPreferences() {
        preferences.edit().clear().commit()
    }

    @Test
    fun roundTripsAndStoresRawMgDlBitPatterns() = runBlocking {
        val range = TargetRange(GlucoseValue.fromMmolL(5.5), GlucoseValue.fromMmolL(10.0))

        store.saveTargetRange(range)

        assertEquals(range, store.observeTargetRange().first())
        assertEquals(
            java.lang.Double.doubleToRawLongBits(range.low.mgDl),
            preferences.getLong("target_low_mg_dl", 0L),
        )
        assertEquals(
            java.lang.Double.doubleToRawLongBits(range.high.mgDl),
            preferences.getLong("target_high_mg_dl", 0L),
        )
    }

    @Test
    fun unsetOrHalfPresentKeysYieldNull() = runBlocking {
        assertNull(store.observeTargetRange().first())

        preferences.edit()
            .putLong("target_low_mg_dl", java.lang.Double.doubleToRawLongBits(70.0))
            .commit()
        assertNull(store.observeTargetRange().first())
    }

    @Test
    fun storedChangesEmitTheCurrentRange() = runBlocking {
        val emissions = mutableListOf<TargetRange?>()
        val range = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(160.0))
        val job = launch(Dispatchers.Unconfined) {
            store.observeTargetRange().collect { emissions += it }
        }
        assertEquals(listOf<TargetRange?>(null), emissions)

        store.saveTargetRange(range)
        shadowOf(Looper.getMainLooper()).idle()
        yield()

        assertEquals(listOf<TargetRange?>(null, range), emissions)
        job.cancel()
    }

    @Test
    fun anInvalidStoredPairYieldsNull() = runBlocking {
        preferences.edit()
            .putLong("target_low_mg_dl", java.lang.Double.doubleToRawLongBits(180.0))
            .putLong("target_high_mg_dl", java.lang.Double.doubleToRawLongBits(70.0))
            .commit()

        assertNull(store.observeTargetRange().first())
    }

    @Test
    fun saveThrowsWhenCommitReturnsFalse() = runBlocking {
        lateinit var editor: SharedPreferences.Editor
        editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "putLong" -> editor
                "commit" -> false
                else -> error("Unexpected editor call ${method.name}")
            }
        } as SharedPreferences.Editor
        val failingPreferences = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "edit" -> editor
                else -> error("Unexpected preferences call ${method.name}")
            }
        } as SharedPreferences

        val failure = runCatching {
            SharedPreferencesLevelBSettingsStore(failingPreferences).saveTargetRange(TargetRange.DEFAULT)
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException, "expected IllegalStateException, got $failure")
    }

    @Test
    fun analyticsPeriodRoundTripsAsDaysString() = runBlocking {
        assertNull(store.observeAnalyticsPeriod().first())

        store.saveAnalyticsPeriod(AnalyticsPeriod.DAYS_30)

        assertEquals(AnalyticsPeriod.DAYS_30, store.observeAnalyticsPeriod().first())
        assertEquals("30", preferences.getString("analytics_period_days", null))
    }

    @Test
    fun unknownOrNonNumericAnalyticsPeriodYieldsNull() = runBlocking {
        preferences.edit().putString("analytics_period_days", "21").commit()
        assertNull(store.observeAnalyticsPeriod().first())

        preferences.edit().putString("analytics_period_days", "abc").commit()
        assertNull(store.observeAnalyticsPeriod().first())
    }

    @Test
    fun analyticsPeriodChangesEmitTheCurrentPeriod() = runBlocking {
        val emissions = mutableListOf<AnalyticsPeriod?>()
        val job = launch(Dispatchers.Unconfined) {
            store.observeAnalyticsPeriod().collect { emissions += it }
        }

        store.saveAnalyticsPeriod(AnalyticsPeriod.DAYS_90)
        shadowOf(Looper.getMainLooper()).idle()
        yield()

        assertEquals(listOf<AnalyticsPeriod?>(null, AnalyticsPeriod.DAYS_90), emissions)
        job.cancel()
    }

    @Test
    fun savingAnalyticsPeriodThrowsWhenCommitReturnsFalse() = runBlocking {
        lateinit var editor: SharedPreferences.Editor
        editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "putString" -> editor
                "commit" -> false
                else -> error("Unexpected editor call ${method.name}")
            }
        } as SharedPreferences.Editor
        val failingPreferences = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "edit" -> editor
                else -> error("Unexpected preferences call ${method.name}")
            }
        } as SharedPreferences

        val failure = runCatching {
            SharedPreferencesLevelBSettingsStore(failingPreferences).saveAnalyticsPeriod(AnalyticsPeriod.DAYS_7)
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException, "expected IllegalStateException, got $failure")
    }
}
