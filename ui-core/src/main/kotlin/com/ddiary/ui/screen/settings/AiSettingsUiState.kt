package com.ddiary.ui.screen.settings

import com.ddiary.diary.AiProvider
import com.ddiary.diary.aiHostOf

/** Immutable state of the AI settings screen (UI spec 0005 section 9); the saved key is only a flag. */
data class AiSettingsUiState(
    val isLoaded: Boolean = false,
    val provider: AiProvider? = null,
    val baseUrl: String = "",
    val model: String = "",
    val keyInput: SecretText = SecretText(),
    val keySaved: Boolean = false,
    val replacingKey: Boolean = false,
    /** The stored consent host, only while it is the saved provider's host. */
    val consentHost: String? = null,
    val setUpProvider: AiProvider? = null,
    val removeKeyDialogVisible: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: Boolean = false,
) {
    val baseUrlInvalid: Boolean
        get() = provider == AiProvider.CUSTOM && baseUrl.isNotBlank() && aiHostOf(baseUrl) == null

    val keyFieldVisible: Boolean get() = !keySaved || replacingKey

    val canSave: Boolean
        get() = isLoaded && !isSaving && model.isNotBlank() && effectiveBaseUrl() != null && keyReady()

    internal fun effectiveBaseUrl(): String? = when (provider) {
        null -> null
        AiProvider.CUSTOM -> aiHostOf(baseUrl)?.let { baseUrl.trim() }
        else -> provider.baseUrl
    }

    private fun keyReady(): Boolean {
        val input = keyInput.value.trim()
        return if (input.isEmpty()) keySaved else input.none { it.isWhitespace() || it.isISOControl() }
    }
}
