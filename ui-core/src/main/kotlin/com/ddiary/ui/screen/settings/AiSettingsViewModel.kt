package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.ApiKey
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.AiAccess
import com.ddiary.diary.AiAvailability
import com.ddiary.diary.AiProvider
import com.ddiary.diary.AiSettings
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.aiAvailability
import com.ddiary.diary.aiHostOf
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder of the AI settings screen: provider, https-only custom URL, model, the key (saved through
 * [AiAccess], never shown again) and consent withdrawal (UI spec 0005 section 9). Every failed action logs one
 * event code and shows the save error; the key, URL path and model never reach a log.
 */
class AiSettingsViewModel(
    private val settings: SettingsRepository,
    private val access: AiAccess,
    private val idGenerator: IdGenerator,
    clock: Clock,
    logger: Logger,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AiSettingsUiState())
    private val effectChannel = Channel<AiSettingsUiEffect>(Channel.BUFFERED)

    val state: StateFlow<AiSettingsUiState> = mutableState.asStateFlow()
    val effects: Flow<AiSettingsUiEffect> = effectChannel.receiveAsFlow()

    private val failureLog = AiSettingsFailureLog(logger, clock)

    init {
        viewModelScope.launch {
            combine(settings.observeAiSettings(), access.keySaved, ::Pair)
                .catch { failure ->
                    mutableState.update { it.copy(saveError = true) }
                    failureLog.failed(TraceId(idGenerator.nextId()), failure)
                }
                .collect { (saved, keySaved) -> mutableState.update { it.merge(saved, keySaved) } }
        }
    }

    fun onProviderSelected(provider: AiProvider) = mutableState.edit { it.copy(provider = provider) }

    fun onBaseUrlChanged(text: String) = mutableState.edit { it.copy(baseUrl = text) }

    fun onModelChanged(text: String) = mutableState.edit { it.copy(model = text) }

    fun onKeyChanged(text: String) = mutableState.edit { it.copy(keyInput = SecretText(text)) }

    fun onReplaceKeyClicked() = mutableState.edit { it.copy(replacingKey = true) }

    fun onRemoveKeyDialogChanged(visible: Boolean) = mutableState.update { it.copy(removeKeyDialogVisible = visible) }

    fun onRemoveKeyConfirmed() = runAction { traceId ->
        access.removeKey(traceId).requireSuccess()
        mutableState.update { it.copy(removeKeyDialogVisible = false, replacingKey = false, keyInput = SecretText()) }
    }

    fun onWithdrawConsentClicked() = runAction { access.withdrawConsent() }

    fun onSaveClicked() {
        val snapshot = state.value
        if (!snapshot.canSave) return
        val baseUrl = requireNotNull(snapshot.effectiveBaseUrl())
        val provider = requireNotNull(snapshot.provider)
        runAction { traceId ->
            val input = snapshot.keyInput.value.trim()
            if (input.isNotEmpty()) access.saveKey(traceId, ApiKey(input)).requireSuccess()
            settings.setAiProvider(provider.code, baseUrl, snapshot.model.trim())
            mutableState.update { it.copy(keyInput = SecretText(), replacingKey = false) }
            effectChannel.send(AiSettingsUiEffect.NavigateBack)
        }
    }

    private fun runAction(block: suspend (TraceId) -> Unit) {
        if (state.value.isSaving) return
        mutableState.update { it.copy(isSaving = true, saveError = false) }
        viewModelScope.launch {
            val traceId = TraceId(idGenerator.nextId())
            val failure = runCatching { block(traceId) }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) failureLog.failed(traceId, failure)
            mutableState.update { it.copy(isSaving = false, saveError = failure != null) }
        }
    }
}

private val AI_SETTINGS_FAILED = LogEventCode("ui.ai_settings_failed")

/** The key store reported a failure result (it logged its own cause, T06.2); the action logs one UI record. */
private class KeyStoreFailedException : Exception()

private fun SecretStoreResult<Unit>.requireSuccess() {
    if (this is SecretStoreResult.Failure) throw KeyStoreFailedException()
}

private fun MutableStateFlow<AiSettingsUiState>.edit(change: (AiSettingsUiState) -> AiSettingsUiState) =
    update { change(it).copy(saveError = false) }

/** One event code per failed action; the throwable is redacted and never carries the key, URL or reply. */
private class AiSettingsFailureLog(private val logger: Logger, private val clock: Clock) {
    fun failed(traceId: TraceId, failure: Throwable) {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = AI_SETTINGS_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }
}

/** The form takes the saved values once; later emissions only refresh the saved key flag and the consent host
 * (consent counts only for the saved provider's host). */
private fun AiSettingsUiState.merge(saved: AiSettings, keySaved: Boolean): AiSettingsUiState {
    val provider = AiProvider.fromCode(saved.provider)
    val loaded = if (isLoaded) {
        this
    } else {
        copy(
            isLoaded = true,
            provider = provider,
            baseUrl = if (provider == AiProvider.CUSTOM) saved.baseUrl.orEmpty() else "",
            model = saved.model.orEmpty(),
        )
    }
    val setUp = aiAvailability(saved, keySaved) != AiAvailability.NotSetUp
    return loaded.copy(
        keySaved = keySaved,
        consentHost = saved.consentHost.takeIf { it == aiHostOf(saved.baseUrl) },
        setUpProvider = provider.takeIf { setUp },
    )
}
