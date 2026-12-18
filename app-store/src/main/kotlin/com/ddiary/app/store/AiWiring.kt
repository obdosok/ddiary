package com.ddiary.app.store

import android.content.Context
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.SecureSecretStore
import com.ddiary.common.TraceId
import com.ddiary.diary.AiAccess
import com.ddiary.diary.AiAccessService
import com.ddiary.diary.SettingsRepository
import com.ddiary.diary.aiClientConfigOrNull
import com.ddiary.llm.openaicompat.OpenAiCompatConfig
import com.ddiary.llm.openaicompat.OpenAiCompatLlmClient
import com.ddiary.platform.keystore.Keystore
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.settings.AiSettingsDependencies
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.flow.first

/**
 * The AI feature of this app: the Keystore-backed key store, the availability and consent access that `:ui-core`
 * sees, and the provider client built on demand from the saved settings and key (T10.39, ADR 0006).
 */
internal class AiWiring(
    context: Context,
    private val settings: SettingsRepository,
    private val logging: LoggingComponents,
) {
    private val secrets: SecureSecretStore = Keystore.create(context, logging.logger, logging.clock)
    private val httpClient by lazy { HttpClient(Android) }

    val access: AiAccess = AiAccessService(settings, secrets, logging.clock, logging.idGenerator)

    val settingsDependencies = AiSettingsDependencies(
        settings = settings,
        access = access,
        idGenerator = logging.idGenerator,
        clock = logging.clock,
        logger = logging.logger,
    )

    /** Null until a known provider, an https URL, a model and a key are saved; consent is checked by the caller. */
    suspend fun createClient(): OpenAiCompatLlmClient? {
        val keyResult = secrets.get(TraceId(logging.idGenerator.nextId()), SecretName.LLM_API_KEY)
        val key = (keyResult as? SecretStoreResult.Success)?.value
        val config = aiClientConfigOrNull(settings.observeAiSettings().first(), key) ?: return null
        return OpenAiCompatLlmClient(
            OpenAiCompatConfig(baseUrl = config.baseUrl, model = config.model, apiKey = config.apiKey),
            httpClient,
        )
    }
}
