package com.ddiary.ui.screen.settings

import com.ddiary.common.ApiKey
import com.ddiary.common.LogEventCode
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreError
import com.ddiary.common.TraceId
import com.ddiary.diary.AiProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AiSettingsViewModelTest {
    private val failedCode = LogEventCode("ui.ai_settings_failed")

    @Test
    fun startsEmptyAndCannotSaveUntilEverythingIsFilled() = runAiTest {
        val viewModel = AiHarness().viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isLoaded)
        assertNull(viewModel.state.value.provider)
        assertFalse(viewModel.state.value.canSave)

        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        assertFalse(viewModel.state.value.canSave, "no key yet")
        viewModel.onKeyChanged("sk-secret")
        assertTrue(viewModel.state.value.canSave)
        viewModel.onModelChanged("  ")
        assertFalse(viewModel.state.value.canSave, "blank model")
    }

    @Test
    fun customUrlMustBeHttps() = runAiTest {
        val viewModel = AiHarness().viewModel()
        advanceUntilIdle()
        viewModel.onProviderSelected(AiProvider.CUSTOM)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("k")

        for (bad in listOf("http://example.com/v1", "example.com", "ftp://x.org", "https://", "https://a b.com")) {
            viewModel.onBaseUrlChanged(bad)
            assertFalse(viewModel.state.value.canSave, bad)
            assertEquals(bad.isNotBlank(), viewModel.state.value.baseUrlInvalid, bad)
        }
        viewModel.onBaseUrlChanged("  https://llm.example.com/v1  ")
        assertTrue(viewModel.state.value.canSave)
        assertFalse(viewModel.state.value.baseUrlInvalid)
    }

    @Test
    fun savingAPresetStoresItsUrlAndTheKeyAndNeverShowsTheKeyAgain() = runAiTest {
        val harness = AiHarness()
        val viewModel = harness.viewModel()
        val effects = collectEffects(viewModel)
        advanceUntilIdle()
        viewModel.onProviderSelected(AiProvider.GEMINI)
        viewModel.onModelChanged(" gemini-x ")
        viewModel.onKeyChanged("sk-secret")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = harness.settings.observeAiSettings().first()
        assertEquals("gemini", saved.provider)
        assertEquals("https://generativelanguage.googleapis.com/v1beta/openai", saved.baseUrl)
        assertEquals("gemini-x", saved.model)
        assertEquals("sk-secret", harness.secrets.storedKey)
        val state = viewModel.state.value
        assertTrue(state.keySaved)
        assertFalse(state.keyFieldVisible)
        assertEquals("", state.keyInput.value)
        assertFalse(state.toString().contains("sk-secret"))
        assertEquals(listOf<AiSettingsUiEffect>(AiSettingsUiEffect.NavigateBack), effects)
        assertTrue(harness.logger.records.isEmpty())
    }

    @Test
    fun replaceShowsTheFieldAgainAndKeepsTheOldKeyWhenLeftEmpty() = runAiTest {
        val harness = AiHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("old-key")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        viewModel.onReplaceKeyClicked()
        assertTrue(viewModel.state.value.keyFieldVisible)
        assertTrue(viewModel.state.value.canSave, "empty replacement keeps the saved key")
        viewModel.onKeyChanged("new-key")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals("new-key", harness.secrets.storedKey)
        assertFalse(viewModel.state.value.keyFieldVisible)
    }

    @Test
    fun removeAsksFirstThenDeletesTheKeyAndKeepsConsent() = runAiTest {
        val harness = AiHarness()
        harness.settings.setAiProvider("openai", "https://api.openai.com/v1", "m")
        harness.settings.setAiConsent("api.openai.com", 5L)
        harness.secrets.put(TraceId("t"), SecretName.LLM_API_KEY, ApiKey("k"))
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onRemoveKeyDialogChanged(true)
        assertTrue(viewModel.state.value.removeKeyDialogVisible)
        viewModel.onRemoveKeyDialogChanged(false)
        assertFalse(viewModel.state.value.removeKeyDialogVisible)
        assertEquals("k", harness.secrets.storedKey)

        viewModel.onRemoveKeyDialogChanged(true)
        viewModel.onRemoveKeyConfirmed()
        advanceUntilIdle()

        assertNull(harness.secrets.storedKey)
        assertFalse(viewModel.state.value.keySaved)
        assertFalse(viewModel.state.value.removeKeyDialogVisible)
        assertNull(viewModel.state.value.setUpProvider)
        assertEquals("api.openai.com", viewModel.state.value.consentHost)
    }

    @Test
    fun consentForAnotherHostThanTheSavedProviderCountsAsNotGiven() = runAiTest {
        val harness = AiHarness()
        harness.settings.setAiProvider("custom", "https://llm.example.com/v1", "m")
        harness.settings.setAiConsent("api.openai.com", 5L)
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        assertNull(viewModel.state.value.consentHost)

        harness.settings.setAiProvider("openai", "https://api.openai.com/v1", "m")
        advanceUntilIdle()
        assertEquals("api.openai.com", viewModel.state.value.consentHost)
    }

    @Test
    fun withdrawClearsConsentAndKeepsTheKey() = runAiTest {
        val harness = AiHarness()
        harness.settings.setAiProvider("anthropic", "https://api.anthropic.com/v1", "m")
        harness.settings.setAiConsent("api.anthropic.com", 5L)
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        assertEquals("api.anthropic.com", viewModel.state.value.consentHost)

        viewModel.onWithdrawConsentClicked()
        advanceUntilIdle()

        assertNull(viewModel.state.value.consentHost)
        assertNull(harness.settings.observeAiSettings().first().consentHost)
        assertEquals("anthropic", harness.settings.observeAiSettings().first().provider)
    }

    @Test
    fun aSecondSaveWhileTheKeyIsBeingStoredIsIgnored() = runAiTest {
        val harness = AiHarness()
        val gate = CompletableDeferred<Unit>()
        harness.secrets.putGate = gate
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("k")

        viewModel.onSaveClicked()
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSaving)
        assertFalse(viewModel.state.value.canSave)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, harness.secrets.putCalls)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun aSecondRemoveWhileTheKeyIsBeingDeletedIsIgnored() = runAiTest {
        val harness = AiHarness()
        harness.secrets.put(TraceId("t"), SecretName.LLM_API_KEY, ApiKey("k"))
        val gate = CompletableDeferred<Unit>()
        harness.secrets.deleteGate = gate
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onRemoveKeyConfirmed()
        viewModel.onRemoveKeyConfirmed()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSaving)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, harness.secrets.deleteCalls)
        assertNull(harness.secrets.storedKey)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun aSecondWithdrawWhileConsentIsBeingClearedIsIgnored() = runAiTest {
        val harness = AiHarness()
        harness.settings.setAiProvider("anthropic", "https://api.anthropic.com/v1", "m")
        harness.settings.setAiConsent("api.anthropic.com", 5L)
        val gate = CompletableDeferred<Unit>()
        harness.settings.clearConsentGate = gate
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onWithdrawConsentClicked()
        viewModel.onWithdrawConsentClicked()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSaving)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, harness.settings.clearConsentCalls)
        assertNull(viewModel.state.value.consentHost)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun aKeyStoreFailureShowsTheErrorLogsOnceAndLeavesSettingsUntouched() = runAiTest {
        val harness = AiHarness()
        harness.secrets.failure = SecretStoreError.STORAGE_FAILED
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("sk-secret")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saveError)
        assertFalse(viewModel.state.value.isSaving)
        assertEquals("sk-secret", viewModel.state.value.keyInput.value, "the entry stays for a retry")
        assertNull(harness.settings.observeAiSettings().first().provider)
        assertEquals(listOf(failedCode), harness.logger.records.map { it.eventCode })
    }

    @Test
    fun aSettingsStorageFailureShowsTheErrorAndLogsOnce() = runAiTest {
        val harness = AiHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        harness.settings.aiFailure = IllegalStateException("disk sk-secret")
        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("sk-secret")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saveError)
        assertFalse(viewModel.state.value.isSaving)
        assertEquals(listOf(failedCode), harness.logger.records.map { it.eventCode })
    }

    @Test
    fun anUnexpectedKeyStoreExceptionAndAFailedRemoveAndWithdrawEachLogOnce() = runAiTest {
        val harness = AiHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        harness.secrets.thrown = IllegalStateException("boom")
        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("k")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(1, harness.logger.records.size)
        assertTrue(viewModel.state.value.saveError)

        harness.secrets.thrown = null
        harness.secrets.failure = SecretStoreError.UNEXPECTED
        viewModel.onRemoveKeyConfirmed()
        advanceUntilIdle()
        assertEquals(2, harness.logger.records.size)
        assertTrue(viewModel.state.value.saveError)

        harness.settings.aiFailure = IllegalStateException("boom")
        viewModel.onWithdrawConsentClicked()
        advanceUntilIdle()
        assertEquals(3, harness.logger.records.size)
        assertTrue(harness.logger.records.all { it.eventCode == failedCode })
    }

    @Test
    fun aFailureWhileObservingTheSettingsLogsOnceAndKeepsSaveDisabled() = runAiTest {
        val harness = AiHarness()
        harness.settings.aiObserveFailure = IllegalStateException("db")
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        assertEquals(listOf(failedCode), harness.logger.records.map { it.eventCode })
        assertFalse(viewModel.state.value.isLoaded)
        assertTrue(viewModel.state.value.saveError)
    }

    @Test
    fun cancellationIsRethrownAndNotLogged() = runAiTest {
        val harness = AiHarness()
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        harness.secrets.thrown = CancellationException("cancelled")
        viewModel.onProviderSelected(AiProvider.OPENAI)
        viewModel.onModelChanged("m")
        viewModel.onKeyChanged("k")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertTrue(harness.logger.records.isEmpty())
        assertFalse(viewModel.state.value.saveError)
    }

    @Test
    fun theRowSummaryNamesTheProviderOnlyWhenSetUpWithAKey() = runAiTest {
        val harness = AiHarness()
        harness.settings.setAiProvider("openai", "https://api.openai.com/v1", "m")
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        assertNull(viewModel.state.value.setUpProvider)

        viewModel.onKeyChanged("k")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(AiProvider.OPENAI, viewModel.state.value.setUpProvider)
    }

    private fun TestScope.collectEffects(viewModel: AiSettingsViewModel): List<AiSettingsUiEffect> {
        val effects = mutableListOf<AiSettingsUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        return effects
    }

    private fun runAiTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
