package com.ddiary.mealai.cli

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Files
import java.nio.file.Path

@Serializable
internal data class DecisionCaseSpec(
    val id: String,
    val text: String? = null,
    /** An image path, relative to the scenario file or absolute; the owner's local files, never committed. */
    val image: String? = null,
    /** Question name to the expected value: `true`/`false` for yes/no, an option value or a score label. */
    val expected: Map<String, JsonPrimitive> = emptyMap(),
)

@Serializable
internal data class DecisionScenarioFile(val version: Int, val cases: List<DecisionCaseSpec>)

internal data class DecisionCase(val id: String, val input: DecisionInput, val expected: Map<String, String>)

/** Loads and validates a labelled scenario file (T05.14); problems are reported as [IllegalArgumentException]. */
internal object DecisionScenarios {
    private const val SUPPORTED_VERSION = 1

    fun load(file: Path): List<DecisionCase> {
        val spec = Json.decodeFromString<DecisionScenarioFile>(Files.readString(file))
        require(spec.version == SUPPORTED_VERSION) { "unsupported scenario version ${spec.version}" }
        require(spec.cases.isNotEmpty()) { "the scenario file has no cases" }
        val ids = spec.cases.map { it.id }
        require(ids.none { it.isBlank() } && ids.toSet().size == ids.size) { "case ids must be non-blank and unique" }
        return spec.cases.map { toCase(it, file.toAbsolutePath().parent) }
    }

    private fun toCase(spec: DecisionCaseSpec, baseDir: Path?): DecisionCase {
        val expected = spec.expected.mapValues { it.value.content }
        expected.forEach { (name, value) -> validateExpected(spec.id, name, value) }
        val image = spec.image?.let { path ->
            val resolved = baseDir?.resolve(path) ?: Path.of(path)
            when (val loaded = CliConfigParser.loadImage(resolved.toString())) {
                is ImageLoadResult.Loaded -> loaded.image
                is ImageLoadResult.Failed -> throw IllegalArgumentException("case ${spec.id}: ${loaded.reason}")
            }
        }
        require(!spec.text.isNullOrBlank() || image != null) { "case ${spec.id} needs a text and/or an image" }
        return DecisionCase(spec.id, DecisionInput(spec.text, image), expected)
    }

    private fun validateExpected(caseId: String, name: String, value: String) {
        val question = DecisionQuestions.all.firstOrNull { it.name == name }
        require(question != null) { "case $caseId: unknown question '$name'" }
        require(value in DecisionQuestions.values(question)) { "case $caseId: '$value' is not a value of '$name'" }
    }
}
