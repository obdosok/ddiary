package com.ddiary.arch

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Ensures every food/unit entry in any JSON data file under a `resources` or `data` folder
 * carries a non-empty `source` attribution (T02.21).
 */
class FoodDataSourceTest {
    @Test
    fun passesWhenAllFoodEntriesHaveNonEmptySource() {
        val validJson = """
            [
              {"name": "Egg", "unit": "piece", "grams": 50, "carbsG": 0.4, "source": "USDA FoodData Central"},
              {"name": "Oats", "unit": "100g", "carbsG": 66.3, "source": "USDA FoodData Central"}
            ]
        """.trimIndent()

        assertEquals(emptyList(), validateFoodDataJson("foods.json", validJson))
    }

    @Test
    fun failsWhenFoodEntryMissingOrBlankSource() {
        val invalidJson = """
            {
              "foods": [
                {"name": "Egg", "carbsG": 0.4, "source": "USDA"},
                {"name": "Bread", "carbsG": 49.0},
                {"name": "Milk", "carbsG": 4.8, "source": "   "}
              ]
            }
        """.trimIndent()

        val violations = validateFoodDataJson("foods.json", invalidJson)
        assertEquals(2, violations.size)
        assertTrue(violations.any { it.contains("Bread") })
        assertTrue(violations.any { it.contains("Milk") })
    }

    @Test
    fun ignoresNonFoodJsonFiles() {
        val settingsJson = """{"theme": "dark", "version": 2}"""
        assertEquals(emptyList(), validateFoodDataJson("settings.json", settingsJson))
    }

    @Test
    fun allRepoFoodDataJsonFilesHaveNonEmptySource() {
        val repoRoot = findRepoRoot()
        val violations = scanFoodDataJsonFiles(repoRoot)
        assertEquals(
            emptyList(),
            violations,
            "Food/unit JSON entries must have a non-empty 'source':\n${violations.joinToString("\n")}",
        )
    }

    internal companion object {
        private val SKIP_DIRS = setOf(".git", ".gradle", "build", "node_modules")
        private val FOOD_ENTRY_KEYS = setOf(
            "carbs",
            "carbsG",
            "carbsPer100g",
            "protein",
            "proteinG",
            "proteinPer100g",
            "fat",
            "fatG",
            "fatPer100g",
            "kcal",
            "grams",
            "gramsPerUnit",
            "portionGrams",
            "unit",
            "units",
            "per100g",
            "macros",
        )

        fun scanFoodDataJsonFiles(rootDir: File): List<String> {
            val violations = mutableListOf<String>()
            val jsonFiles = rootDir.walkTopDown()
                .onEnter { dir -> dir.name !in SKIP_DIRS }
                .filter { file -> file.isFile && file.extension.equals("json", ignoreCase = true) }
                .filter { file -> isMainResourcesOrDataPath(file.relativeTo(rootDir).path) }
                .toList()

            for (file in jsonFiles) {
                val rel = file.relativeTo(rootDir).path.replace('\\', '/')
                violations.addAll(validateFoodDataJson(rel, file.readText()))
            }
            return violations
        }

        fun validateFoodDataJson(fileLabel: String, jsonText: String): List<String> {
            val root = MinimalJsonParser(jsonText).parseValue()
            val candidateEntries = if (root != null) extractCandidateEntries(root) else emptyList()
            return candidateEntries.mapIndexedNotNull { index, entry ->
                val source = entry["source"] as? String
                if (source.isNullOrBlank()) {
                    val label = (entry["name"] as? String) ?: (entry["id"] as? String) ?: "entry#$index"
                    "$fileLabel: entry '$label' is missing a non-empty 'source'"
                } else {
                    null
                }
            }
        }

        private fun isMainResourcesOrDataPath(relativePath: String): Boolean {
            val normalized = "/" + relativePath.replace('\\', '/')
            val isTestPath = normalized.contains("Test/")
            val inDataOrResources = normalized.contains("/resources/") || normalized.contains("/data/")
            return !isTestPath && inDataOrResources
        }

        private fun extractCandidateEntries(root: Any): List<Map<String, Any?>> {
            val lists = when (root) {
                is List<*> -> listOf(root)
                is Map<*, *> -> root.values.filterIsInstance<List<*>>()
                else -> emptyList()
            }
            val result = mutableListOf<Map<String, Any?>>()
            for (list in lists) {
                val objects = list.filterIsInstance<Map<*, *>>()
                    .map { map -> map.entries.associate { (k, v) -> k.toString() to v } }
                if (objects.any { obj -> obj.keys.any { it in FOOD_ENTRY_KEYS } }) {
                    result.addAll(objects)
                }
            }
            return result
        }

        private fun findRepoRoot(): File {
            var dir: File? = File(System.getProperty("user.dir")).absoluteFile
            while (dir != null) {
                if (File(dir, "settings.gradle.kts").exists()) {
                    return dir
                }
                dir = dir.parentFile
            }
            return File(System.getProperty("user.dir")).absoluteFile
        }
    }
}

private class MinimalJsonParser(private val input: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (pos >= input.length) return null
        return when (input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't', 'f' -> parseBoolean()
            'n' -> parseNull()
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        val map = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (pos < input.length && input[pos] == '}') {
            pos++
            return map
        }
        while (pos < input.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            if (pos < input.length && input[pos] == ':') pos++
            map[key] = parseValue()
            skipWhitespace()
            if (pos < input.length && input[pos] == ',') {
                pos++
            } else {
                if (pos < input.length && input[pos] == '}') pos++
                break
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (pos < input.length && input[pos] == ']') {
            pos++
            return list
        }
        while (pos < input.length) {
            list.add(parseValue())
            skipWhitespace()
            if (pos < input.length && input[pos] == ',') {
                pos++
            } else {
                if (pos < input.length && input[pos] == ']') pos++
                break
            }
        }
        return list
    }

    private fun parseString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            if (ch == '"') break
            if (ch == '\\' && pos < input.length) {
                val esc = input[pos++]
                sb.append(
                    when (esc) {
                        'n' -> '\n'
                        'r' -> '\r'
                        't' -> '\t'
                        'u' -> parseUnicodeEscape()
                        else -> esc
                    },
                )
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun parseUnicodeEscape(): Char {
        val hexLen = 4
        val code = if (pos + hexLen <= input.length) {
            input.substring(pos, pos + hexLen).toIntOrNull(HEX_RADIX)
        } else {
            null
        }
        return if (code != null) {
            pos += hexLen
            code.toChar()
        } else {
            '?'
        }
    }

    private fun parseBoolean(): Boolean =
        if (input.startsWith("true", pos)) {
            pos += TRUE_LEN
            true
        } else {
            pos += FALSE_LEN
            false
        }

    private fun parseNull(): Any? {
        pos += NULL_LEN
        return null
    }

    private fun parseNumber(): Number {
        val start = pos
        while (pos < input.length && input[pos] in NUMBER_CHARS) {
            pos++
        }
        val token = input.substring(start, pos)
        return token.toLongOrNull() ?: token.toDoubleOrNull() ?: 0
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) {
            pos++
        }
    }

    private companion object {
        const val HEX_RADIX = 16
        const val TRUE_LEN = 4
        const val FALSE_LEN = 5
        const val NULL_LEN = 4
        const val NUMBER_CHARS = "-0123456789.eE+"
    }
}
