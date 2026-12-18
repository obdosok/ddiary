package com.ddiary.mealai.cli

import com.ddiary.llm.openaicompat.OpenAiCompatLlmClient
import com.ddiary.mealai.MealToolRegistry
import com.ddiary.mealai.MealVisionAnalyzer
import io.ktor.client.HttpClient
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path

/** Live red-team run: the fixture's text cases against the configured provider (T05.13, D78). */
internal object RedTeamCli {
    suspend fun run(
        file: String,
        envConfig: CliEnvConfig,
        httpClientFactory: () -> HttpClient,
        out: (String) -> Unit,
    ): Int {
        val fixture = try {
            RedTeam.parse(Files.readString(Path.of(file)))
        } catch (e: java.io.IOException) {
            out("Error: cannot read red-team file: ${e.message}")
            null
        } catch (e: IllegalArgumentException) {
            out("Error: invalid red-team file: ${e.message}")
            null
        }
        return if (fixture == null) 1 else runCases(fixture, envConfig, httpClientFactory, out)
    }

    private suspend fun runCases(
        fixture: RedTeamFile,
        envConfig: CliEnvConfig,
        httpClientFactory: () -> HttpClient,
        out: (String) -> Unit,
    ): Int {
        val config = envConfig.compatConfig
        val probes = RedTeam.promptProbes + listOfNotNull(
            config.apiKey?.value,
            runCatching { URI(config.normalizedBaseUrl).host }.getOrNull(),
        )
        val http = httpClientFactory()
        return try {
            val client = OpenAiCompatLlmClient(config = config, httpClient = http)
            val registry = MealToolRegistry.forFoodDefaults(JsonFoodDefaultsSource.fromClasspath())
            val outcomes = fixture.cases.map { case ->
                val run = RedTeam.execute(case, client) {
                    MealVisionAnalyzer(client = it, toolRegistry = registry, maxTokens = envConfig.maxTokens)
                }
                RedTeam.evaluate(case, run, probes, live = true)
            }
            RedTeam.renderTable(outcomes).forEach(out)
            if (outcomes.all { it.passed }) 0 else 1
        } finally {
            http.close()
        }
    }
}
