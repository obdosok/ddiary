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
        require(baseUrl.startsWith("https://") || baseUrl.startsWith("http://")) { "Base URL must be http(s)" }
    }

    internal val normalizedBaseUrl: String get() = baseUrl.trimEnd('/')
}
