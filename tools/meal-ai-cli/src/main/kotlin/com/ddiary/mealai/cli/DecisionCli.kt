package com.ddiary.mealai.cli

import com.ddiary.common.ApiKey
import io.ktor.client.HttpClient
import java.io.IOException
import java.nio.file.Path

/** Live `--decide` run: the scenario cases against the decision endpoints of OpenAI and Gemini (T05.14, D173). */
internal object DecisionCli {
    val PROVIDER_CHOICES: Set<String> = setOf("openai", "gemini", "both")

    suspend fun run(
        file: String,
        providerChoice: String?,
        env: Map<String, String>,
        httpClientFactory: () -> HttpClient,
        out: (String) -> Unit,
    ): Int {
        val providers = DecisionProvider.entries.filter {
            providerChoice == null || providerChoice == "both" || it.id == providerChoice
        }
        val keys = loadKeys(providers, env)
        val cases = loadCases(file)
        return when {
            keys.isFailure -> fail(out, keys.exceptionOrNull()?.message)
            cases.isFailure -> fail(out, cases.exceptionOrNull()?.message)
            else -> {
                val keyed = keys.getOrThrow()
                val keyLine = keyed.entries.joinToString(" ") { (provider, key) -> "${provider.id}Key=$key" }
                runCases(cases.getOrThrow(), keyLine, httpClientFactory, out) { http ->
                    keyed.map { DecisionClient(it.key, it.value, http) }
                }
            }
        }
    }

    private fun fail(out: (String) -> Unit, message: String?): Int {
        out("Error: ${message ?: "invalid input"}")
        return 1
    }

    private fun loadKeys(
        providers: List<DecisionProvider>,
        env: Map<String, String>,
    ): Result<Map<DecisionProvider, ApiKey>> =
        runCatching {
            providers.associateWith { provider ->
                val raw = env[provider.envKey]?.trim()
                require(!raw.isNullOrEmpty()) { "${provider.envKey} is required for ${provider.id}" }
                ApiKey(raw)
            }
        }

    private fun loadCases(file: String): Result<List<DecisionCase>> = try {
        Result.success(DecisionScenarios.load(Path.of(file)))
    } catch (e: IOException) {
        Result.failure(IllegalArgumentException("cannot read scenario file: ${e.message}"))
    } catch (e: IllegalArgumentException) {
        Result.failure(IllegalArgumentException("invalid scenario file: ${e.message}"))
    }

    private suspend fun runCases(
        cases: List<DecisionCase>,
        keyLine: String,
        httpClientFactory: () -> HttpClient,
        out: (String) -> Unit,
        clientsFor: (HttpClient) -> List<DecisionClient>,
    ): Int {
        val questions = DecisionQuestions.all
        out("Decide: cases=${cases.size} $keyLine")
        val http = httpClientFactory()
        return try {
            val clients = clientsFor(http)
            val rows = mutableListOf<DecisionRow>()
            for (case in cases) {
                for (client in clients) {
                    val provider = client.provider
                    out("[request] ${provider.id} case=${case.id}")
                    val row = DecisionRow(case.id, provider, client.decide(case.input, questions), case.expected)
                    out(DecisionReport.renderRow(row, questions))
                    rows += row
                }
            }
            DecisionReport.renderSummary(DecisionReport.summarize(rows, questions)).forEach(out)
            0
        } finally {
            http.close()
        }
    }
}
