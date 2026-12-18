package com.ddiary.diary

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.Flow

/**
 * What `:ui-core` sees of the AI feature: availability, the saved-key flag, and the consent and key actions.
 * The apps build it ([AiAccessService]) together with the provider client; T04.32 adds the analyze call.
 */
interface AiAccess {
    val availability: Flow<AiAvailability>

    /** Whether a key is stored; the key itself is never exposed. */
    val keySaved: Flow<Boolean>

    suspend fun saveKey(traceId: TraceId, key: ApiKey): SecretStoreResult<Unit>

    suspend fun removeKey(traceId: TraceId): SecretStoreResult<Unit>

    /**
     * Stores [host] and the time as the user's consent, only while [host] is still the saved provider's host.
     * Returns false and stores nothing when the provider changed since the dialog named [host].
     */
    suspend fun agreeToConsent(host: String): Boolean

    /** Clears the consent host and time; the key and provider stay. */
    suspend fun withdrawConsent()
}
