package com.ddiary.food.openfoodfacts

/** Open Food Facts endpoint settings; the User-Agent names the app only, never a person (threat model). */
data class OpenFoodFactsConfig(
    val baseUrl: String = "https://world.openfoodfacts.org",
    val userAgent: String = "ddiary",
    val connectTimeoutMs: Long = 5_000,
    val requestTimeoutMs: Long = 10_000,
) {
    init {
        require(connectTimeoutMs > 0 && requestTimeoutMs > 0) { "Timeouts must be positive" }
        require(ALLOWED_BASE_URL.matches(baseUrl)) { "Base URL must be https, or http only for 127.0.0.1 or [::1]" }
    }

    internal val normalizedBaseUrl: String get() = baseUrl.trimEnd('/')

    private companion object {
        /** Cleartext HTTP only for loopback test servers (threat model). */
        val ALLOWED_BASE_URL = Regex(
            """https://[^/?#@:\s\[\]]+(:\d+)?([/?#]\S*)?|http://(127\.0\.0\.1|\[::1])(:\d+)?([/?#]\S*)?""",
        )
    }
}
