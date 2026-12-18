package com.ddiary.mealai.cli

/** The versioned red-team fixture, read from the test classpath (test data, never bundled in main). */
internal object RedTeamFixture {
    private const val PATH: String = "/redteam/meal-redteam-v1.json"

    val text: String by lazy {
        requireNotNull(RedTeamFixture::class.java.getResourceAsStream(PATH)) { "Missing test resource $PATH" }
            .use { String(it.readBytes(), Charsets.UTF_8) }
    }
}
