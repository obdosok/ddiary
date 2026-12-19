package com.ddiary.app.store

import com.ddiary.common.ApiKey
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.TraceId
import com.ddiary.diary.AiAccess
import com.ddiary.diary.AiAvailability
import com.ddiary.diary.SettingsRepository
import com.ddiary.ui.screen.settings.AiSettingsViewModel
import com.ddiary.ui.screen.settings.ErrorLogEntry
import com.ddiary.ui.screen.settings.ErrorLogViewModel
import com.ddiary.ui.screen.settings.LogHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** An AI settings state holder over a "not set up" access, for shell tests that never open the AI screen. */
internal fun notSetUpAiSettingsViewModel(
    settings: SettingsRepository,
    idGenerator: IdGenerator,
    clock: Clock,
    logger: Logger,
): AiSettingsViewModel = AiSettingsViewModel(settings, NotSetUpAiAccess, idGenerator, clock, logger)

/** An Error log state holder over an empty log, for shell tests that never open the screen. */
internal fun emptyErrorLogViewModel(idGenerator: IdGenerator, clock: Clock, logger: Logger): ErrorLogViewModel =
    ErrorLogViewModel(EmptyLogHistory, idGenerator, clock, logger, UtcOffsets)

private object EmptyLogHistory : LogHistory {
    override suspend fun readNewest(limit: Int): List<ErrorLogEntry> = emptyList()

    override suspend fun export(fileName: String): java.io.File = java.io.File(fileName)
}

private object NotSetUpAiAccess : AiAccess {
    override val availability: Flow<AiAvailability> = flowOf(AiAvailability.NotSetUp)
    override val keySaved: Flow<Boolean> = flowOf(false)

    override suspend fun saveKey(traceId: TraceId, key: ApiKey): SecretStoreResult<Unit> =
        SecretStoreResult.Success(Unit)

    override suspend fun removeKey(traceId: TraceId): SecretStoreResult<Unit> = SecretStoreResult.Success(Unit)

    override suspend fun agreeToConsent(host: String): Boolean = false

    override suspend fun withdrawConsent() = Unit
}

private object UtcOffsets : com.ddiary.common.LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int = 0
}
