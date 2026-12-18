package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.AiSettings
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightAiSettingsTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun readsAllNullByDefault() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))

        assertEquals(AiSettings(), repository.observeAiSettings().first())
    }

    @Test
    fun providerAndConsentAreWrittenIndependentlyAndSurviveReopening() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))

        repository.setAiProvider("custom", "https://api.example.com/v1", "model-x")
        repository.setAiConsent("api.example.com", 1234L)

        val expected = AiSettings("custom", "https://api.example.com/v1", "model-x", "api.example.com", 1234L)
        assertEquals(expected, repository.observeAiSettings().first())
        val reopened = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        assertEquals(expected, reopened.observeAiSettings().first())

        repository.setAiProvider("preset", null, null)
        assertEquals(
            AiSettings("preset", null, null, "api.example.com", 1234L),
            repository.observeAiSettings().first(),
        )
    }

    @Test
    fun clearingConsentKeepsTheProviderChoice() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.setAiProvider("custom", "https://h/v1", "m")
        repository.setAiConsent("h", 5L)

        repository.clearAiConsent()

        assertEquals(AiSettings("custom", "https://h/v1", "m", null, null), repository.observeAiSettings().first())
    }

    @Test
    fun clearingConsentWithoutARowStillLeavesDefaults() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))

        repository.clearAiConsent()

        assertEquals(AiSettings(), repository.observeAiSettings().first())
        assertEquals(DisplayUnit.MG_DL, repository.observeDisplayUnit().first())
    }

    @Test
    fun aiWritesLeaveTheOtherSettingsUntouchedAndViceVersa() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        repository.setDefaultInjectionSite(InjectionSite.THIGH)

        repository.setAiProvider("custom", "https://h/v1", "m")
        repository.setAiConsent("h", 5L)
        repository.clearAiConsent()

        assertEquals(DisplayUnit.MMOL_L, repository.observeDisplayUnit().first())
        assertEquals(InjectionSite.THIGH, repository.observeDefaultInjectionSite().first())

        repository.setDisplayUnit(DisplayUnit.MG_DL)
        repository.setDefaultInjectionSite(null)
        assertEquals(AiSettings("custom", "https://h/v1", "m", null, null), repository.observeAiSettings().first())
    }
}
