package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `:core:domain` subpackages must not import each other; shared types live in the `com.ddiary.domain` root
 * package (docs/specs/0001-core-domain.md, Subpackage isolation; T02.27).
 */
class DomainSubpackageIsolationTest {
    @Test
    fun flagsImportsBetweenSubpackagesAndIgnoresRootAndOwnSubpackage() {
        val files = listOf(
            DomainFile("glucose/GlucoseValue.kt", "com.ddiary.domain.glucose", emptyList()),
            DomainFile(
                "meal/MealDraft.kt",
                "com.ddiary.domain.meal",
                listOf("com.ddiary.domain.glucose.GlucoseValue", "com.ddiary.domain.meal.Macronutrients"),
            ),
            DomainFile("Clock.kt", "com.ddiary.domain", listOf("com.ddiary.domain.meal.MealDraft")),
            DomainFile("insulin/Dose.kt", "com.ddiary.domain.insulin", listOf("com.ddiary.domain.Clock")),
        )

        val violations = findCrossSubpackageImports(files)

        assertEquals(1, violations.size)
        assertTrue(violations.single().contains("meal/MealDraft.kt"))
        assertTrue(violations.single().contains("glucose"))
    }

    @Test
    fun coreDomainSubpackagesDoNotImportEachOther() {
        val files = Konsist.scopeFromProduction().files
            .filter { it.path.replace('\\', '/').contains("core/domain/src/") }
            .map { file ->
                DomainFile(
                    path = file.path.replace('\\', '/').substringAfter("core/domain/src/"),
                    packageName = SourceText.packageName(file.text) ?: file.packagee?.name.orEmpty(),
                    imports = SourceText.imports(file.text),
                )
            }
        assertTrue(files.isNotEmpty(), "Expected non-empty :core:domain production scope")

        val violations = findCrossSubpackageImports(files)

        assertEquals(
            emptyList(),
            violations,
            "Move shared types to the com.ddiary.domain root package:\n${violations.joinToString("\n")}",
        )
    }

    @Test
    fun bomPrefixedImportStillCountsAsCrossSubpackageImport() {
        val bomPrefixed = "\uFEFFpackage com.ddiary.domain.meal\n\nimport com.ddiary.domain.glucose.GlucoseValue\n"
        val files = listOf(
            DomainFile("glucose/GlucoseValue.kt", "com.ddiary.domain.glucose", emptyList()),
            DomainFile("meal/MealDraft.kt", "com.ddiary.domain.meal", SourceText.imports(bomPrefixed)),
        )

        val violations = findCrossSubpackageImports(files)

        assertEquals(1, violations.size, "Got: $violations")
    }

    internal data class DomainFile(val path: String, val packageName: String, val imports: List<String>)

    private companion object {
        const val ROOT = "com.ddiary.domain"

        fun subpackageOf(name: String): String? =
            name.removePrefix("$ROOT.").takeIf { name.startsWith("$ROOT.") }?.substringBefore('.')

        fun findCrossSubpackageImports(files: List<DomainFile>): List<String> {
            val subpackages = files.mapNotNull { subpackageOf(it.packageName) }.toSet()
            return files.flatMap { file ->
                val own = subpackageOf(file.packageName) ?: return@flatMap emptyList()
                file.imports.mapNotNull { import ->
                    val other = subpackageOf(import)
                    if (other != null && other != own && other in subpackages) {
                        "${file.path}: '$own' imports '$other' ($import)"
                    } else {
                        null
                    }
                }
            }
        }
    }
}
