package com.ddiary.diary

/** Whether an AI request may be sent now (UI spec 0005 section 9, spec 7.4); carries no key or URL path. */
sealed interface AiAvailability {
    /** No provider, model or key yet. */
    data object NotSetUp : AiAvailability

    /** Set up, but the user has not agreed to send meals to [host] (first request, or the host changed). */
    data class NeedsConsent(val providerName: String, val host: String) : AiAvailability

    data object Ready : AiAvailability
}
