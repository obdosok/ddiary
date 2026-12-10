package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue as assertKonsistTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Deterministic code-hygiene fitness tests enforced by Konsist (T02.21).
 *
 * Rules:
 * - No Cyrillic in Kotlin main source sets (except spec-linked allowlist).
 * - No property initialized with a listOf/setOf/mapOf literal of > 10 elements in main source sets (except allowlist).
 * - String literals starting with "You are" only in files named *Prompts.kt.
 */
class CodeHygieneArchTest {
    @Test
    fun cyrillicRuleDetectsViolationsAndRespectsAllowlist() {
        val sample = "val greeting = \"Привет\""
        assertEquals(listOf(1), findCyrillicLines(sample))
        assertTrue(findCyrillicLines("val greeting = \"Hello\"").isEmpty())
        assertTrue(
            isAllowlisted(
                "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/DosingAdviceGuardrail.kt",
                CYRILLIC_ALLOWLIST,
            ),
        )
        assertTrue(
            !isAllowlisted(
                "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt",
                CYRILLIC_ALLOWLIST,
            ),
        )
    }

    @Test
    fun largeCollectionRuleCountsTopLevelElementsAndFlagsAboveTen() {
        val ten = "listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)"
        val eleven = "mapOf(\"a\" to listOf(1, 2), \"b\" to 2, \"c\" to 3, \"d\" to 4, \"e\" to 5, " +
            "\"f\" to 6, \"g\" to 7, \"h\" to 8, \"i\" to 9, \"j\" to 10, \"k\" to 11)"
        assertEquals(MAX_COLLECTION_ELEMENTS, countLiteralCollectionElements(ten))
        assertEquals(MAX_COLLECTION_ELEMENTS + 1, countLiteralCollectionElements(eleven))
        assertEquals(null, countLiteralCollectionElements("emptyList()"))
    }

    @Test
    fun promptStringRuleAllowsPromptsFilesAndFlagsOtherFiles() {
        val promptCode = "val system = \"You are a meal analyzer.\""
        assertTrue(findMisplacedPromptLines("MealPrompts.kt", promptCode).isEmpty())
        assertEquals(listOf(1), findMisplacedPromptLines("MealAnalyzer.kt", promptCode))
    }

    @Test
    fun multilineRawStringRuleAllowsPromptsAndSchemaFilesAndSingleLineRawStrings() {
        val multiline = "val schema = \"\"\"\n{\"type\":\"object\"}\n\"\"\""
        val singleLine = "val rx = Regex(\"\"\"\\d+\"\"\")"
        assertEquals(listOf(1), findDisallowedMultilineRawStringLines("MealDraft.kt", multiline))
        assertTrue(findDisallowedMultilineRawStringLines("MealDraft.kt", singleLine).isEmpty())
        assertTrue(findDisallowedMultilineRawStringLines("MealPrompts.kt", multiline).isEmpty())
        assertTrue(findDisallowedMultilineRawStringLines("MealDraftSchema.kt", multiline).isEmpty())
    }

    @Test
    fun noCyrillicInKotlinMainSourceSets() {
        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")
        assertAllowlistHasReasons(CYRILLIC_ALLOWLIST)

        scope.files.assertKonsistTrue(
            additionalMessage = "Kotlin main source sets must not contain Cyrillic (unless allowlisted with spec link)",
        ) { file ->
            isAllowlisted(file.path, CYRILLIC_ALLOWLIST) || findCyrillicLines(file.text).isEmpty()
        }
    }

    @Test
    fun noLargeCollectionLiteralsInMainProperties() {
        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")
        assertAllowlistHasReasons(LARGE_COLLECTION_ALLOWLIST)

        scope.properties().assertKonsistTrue(
            additionalMessage = "Main properties must not use listOf/setOf/mapOf literals with " +
                "> $MAX_COLLECTION_ELEMENTS elements",
        ) { prop ->
            val filePath = prop.containingFile.path
            if (isAllowlisted(filePath, LARGE_COLLECTION_ALLOWLIST)) {
                true
            } else {
                val count = countLiteralCollectionElements(prop.text)
                count == null || count <= MAX_COLLECTION_ELEMENTS
            }
        }
    }

    @Test
    fun youArePromptLiteralsOnlyLiveInPromptsFiles() {
        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")

        scope.files.assertKonsistTrue(
            additionalMessage = "String literals starting with \"You are\" are only allowed in *Prompts.kt files",
        ) { file ->
            findMisplacedPromptLines(file.nameWithExtension, file.text).isEmpty()
        }
    }

    @Test
    fun multilineRawStringsOnlyLiveInPromptsOrSchemaFiles() {
        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")
        assertAllowlistHasReasons(MULTILINE_RAW_STRING_ALLOWLIST)

        scope.files.assertKonsistTrue(
            additionalMessage = "Multi-line raw string literals are only allowed in *Prompts.kt or *Schema*.kt files " +
                "(unless allowlisted with spec link)",
        ) { file ->
            isAllowlisted(file.path, MULTILINE_RAW_STRING_ALLOWLIST) ||
                findDisallowedMultilineRawStringLines(file.nameWithExtension, file.text).isEmpty()
        }
    }

    private fun assertAllowlistHasReasons(allowlist: Map<String, String>) {
        allowlist.forEach { (path, reason) ->
            assertTrue(reason.isNotBlank(), "Allowlist entry '$path' must include a one-line reason linking the spec")
        }
    }

    private fun isAllowlisted(filePath: String, allowlist: Map<String, String>): Boolean {
        val normalized = filePath.replace('\\', '/')
        return allowlist.keys.any { suffix -> normalized.endsWith(suffix) }
    }

    internal companion object {
        const val MAX_COLLECTION_ELEMENTS = 10
        private val CYRILLIC_PATTERN = Regex("[\\u0400-\\u04FF]")
        private val COLLECTION_CALL_PATTERN = Regex("\\b(?:listOf|setOf|mapOf)\\s*(?:<[^>]+>)?\\s*\\(")
        private val PROMPT_LITERAL_PATTERN = Regex("\"{1,3}You are")
        private val RAW_STRING_LITERAL_PATTERN = Regex("\"\"\"[\\s\\S]*?\"\"\"")

        // Allowlist of main Kotlin files permitted to contain Cyrillic (path suffix -> spec-linked reason).
        val CYRILLIC_ALLOWLIST: Map<String, String> = mapOf(
            "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/DosingAdviceGuardrail.kt" to
                "RU dosing-advice patterns, spec 7.4",
        )

        // Allowlist of main Kotlin files permitted to have >10-element collection literals
        // (path suffix -> spec-linked reason).
        val LARGE_COLLECTION_ALLOWLIST: Map<String, String> = emptyMap()

        // Allowlist of main Kotlin files permitted to contain multi-line raw string literals
        // outside *Prompts.kt / *Schema*.kt (path suffix -> spec-linked reason).
        val MULTILINE_RAW_STRING_ALLOWLIST: Map<String, String> = emptyMap()

        fun findDisallowedMultilineRawStringLines(fileName: String, text: String): List<Int> {
            val isAllowedFile = fileName.endsWith("Prompts.kt") ||
                (fileName.contains("Schema") && fileName.endsWith(".kt"))
            if (isAllowedFile) {
                return emptyList()
            }
            return RAW_STRING_LITERAL_PATTERN.findAll(text)
                .filter { match -> match.value.contains('\n') }
                .map { match -> text.substring(0, match.range.first).count { it == '\n' } + 1 }
                .toList()
        }

        fun findCyrillicLines(text: String): List<Int> =
            text.lines().mapIndexedNotNull { idx, line ->
                if (CYRILLIC_PATTERN.containsMatchIn(line)) idx + 1 else null
            }

        fun findMisplacedPromptLines(fileName: String, text: String): List<Int> {
            if (fileName.endsWith("Prompts.kt")) {
                return emptyList()
            }
            return text.lines().mapIndexedNotNull { idx, line ->
                if (PROMPT_LITERAL_PATTERN.containsMatchIn(line)) idx + 1 else null
            }
        }

        fun countLiteralCollectionElements(declarationText: String): Int? {
            val match = COLLECTION_CALL_PATTERN.find(declarationText) ?: return null
            val openParenIdx = match.range.last
            return countArgumentsInsideParens(declarationText, openParenIdx)
        }

        private fun countArgumentsInsideParens(text: String, openParenIdx: Int): Int? {
            var depth = 0
            var commas = 0
            var idx = openParenIdx + 1

            while (idx < text.length) {
                val ch = text[idx]
                when {
                    ch == '"' -> idx = skipStringLiteral(text, idx)
                    ch == '(' || ch == '[' || ch == '{' -> depth++
                    ch == ')' && depth == 0 -> return finalizeElementCount(text, openParenIdx, idx, commas)
                    ch == ')' || ch == ']' || ch == '}' -> depth--
                    ch == ',' && depth == 0 -> commas++
                }
                idx++
            }
            return null
        }

        private fun skipStringLiteral(text: String, startQuoteIdx: Int): Int {
            var idx = startQuoteIdx + 1
            while (idx < text.length) {
                if (text[idx] == '\\') {
                    idx += 2
                } else if (text[idx] == '"') {
                    return idx
                } else {
                    idx++
                }
            }
            return text.length - 1
        }

        private fun finalizeElementCount(text: String, openParenIdx: Int, closeParenIdx: Int, commas: Int): Int {
            val inner = text.substring(openParenIdx + 1, closeParenIdx).trim()
            return when {
                inner.isEmpty() -> 0
                inner.endsWith(",") -> commas
                else -> commas + 1
            }
        }
    }
}
