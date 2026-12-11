package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoClassDeclaration
import com.lemonappdev.konsist.api.provider.KoContainingDeclarationProvider
import com.lemonappdev.konsist.api.provider.modifier.KoVisibilityModifierProvider
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Enforces the `## Domain Concepts` ownership registry in `docs/specs/0001-core-domain.md` (T02.23).
 *
 * A public production type matching a concept's pattern may only live in the owning module.
 * Temporary base-branch allowlist entries must name a task ID and fail once they no longer violate.
 */
class DomainConceptRegistryTest {
    @Test
    fun parsesMarkdownRegistryTableIncludingGlobsAndQualifiers() {
        val sample = """
            # Spec
            ## Domain Concepts
            Intro text.

            | Concept | Owning module | Owning task | Type-name patterns |
            | :--- | :--- | :--- | :--- |
            | `GlucoseValue` | `:core:domain` | [T01.3](../tasks/C01/T01.3.md) | `GlucoseValue` |
            | `NaturalUnit` | `:core:domain` | [T01.6](../tasks/C01/T01.6.md) | `*Unit` (enum) |
            | `MealComponent` | `:core:domain` | [T01.6](../tasks/C01/T01.6.md) | `*Component` (holds `Macronutrients`) |
            | `Clock` | `:core:domain` | [T01.12](../tasks/C01/T01.12.md) | `Clock`, `LocalOffsetResolver` |

            ## Other Section
        """.trimIndent()

        val entries = DomainConceptRegistry.parseTable(sample)
        assertEquals(4, entries.size)
        assertEquals("GlucoseValue", entries[0].concept)
        assertEquals(":core:domain", entries[0].owningModule)
        assertEquals("T01.3", entries[0].owningTask)
        assertEquals(listOf(TypeNamePattern("GlucoseValue")), entries[0].patterns)

        assertEquals(listOf(TypeNamePattern("*Unit", enumOnly = true)), entries[1].patterns)
        assertEquals(
            listOf(TypeNamePattern("*Component", requiresTypeRef = "Macronutrients")),
            entries[2].patterns,
        )
        assertEquals(
            listOf(TypeNamePattern("Clock"), TypeNamePattern("LocalOffsetResolver")),
            entries[3].patterns,
        )
    }

    @Test
    fun patternMatchingRespectsEnumAndTypeRefQualifiers() {
        val unitPattern = TypeNamePattern("*Unit", enumOnly = true)
        assertTrue(unitPattern.matches("NaturalUnit", isEnum = true, declarationText = "enum class NaturalUnit"))
        assertFalse(unitPattern.matches("NaturalUnit", isEnum = false, declarationText = "class NaturalUnit"))
        assertFalse(unitPattern.matches("UnitHelper", isEnum = true, declarationText = "enum class UnitHelper"))

        val componentPattern = TypeNamePattern("*Component", requiresTypeRef = "Macronutrients")
        assertTrue(
            componentPattern.matches(
                "MealDraftComponent",
                isEnum = false,
                declarationText = "data class MealDraftComponent(val macrosPerUnit: Macronutrients)",
            ),
        )
        assertFalse(
            componentPattern.matches(
                "UiButtonComponent",
                isEnum = false,
                declarationText = "class UiButtonComponent(val label: String)",
            ),
        )
    }

    @Test
    fun derivesGradleModulePathFromRelativeSourcePath() {
        assertEquals(
            ":core:domain",
            DomainConceptRegistry.moduleFromRelativePath("core/domain/src/commonMain/kotlin/Foo.kt"),
        )
        assertEquals(
            ":meal-ai",
            DomainConceptRegistry.moduleFromRelativePath("meal-ai/src/commonMain/kotlin/Foo.kt"),
        )
        assertEquals(
            ":meal-ai:openai-compat",
            DomainConceptRegistry.moduleFromRelativePath("meal-ai/openai-compat/src/commonMain/kotlin/Foo.kt"),
        )
    }

    @Test
    fun flagsUnallowlistedViolationsAndFailsOnStaleAllowlistEntries() {
        val entries = listOf(
            DomainConceptEntry(
                "NaturalUnit",
                ":core:domain",
                "T01.6",
                listOf(TypeNamePattern("*Unit", enumOnly = true)),
            ),
            DomainConceptEntry(
                "MealComponent",
                ":core:domain",
                "T01.6",
                listOf(TypeNamePattern("*Component", requiresTypeRef = "Macronutrients")),
            ),
        )
        val mealDraftPath = "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt"
        val staleKey = AllowlistKey(mealDraftPath, "MealDraftComponent")
        val allowlist = mapOf(
            AllowlistKey(mealDraftPath, "NaturalUnit") to "T05.9 temporary",
            staleKey to "T05.9 stale in same file",
        )
        val candidates = listOf(
            PublicTypeCandidate(
                relativeFilePath = "core/domain/src/commonMain/kotlin/com/ddiary/domain/NaturalUnit.kt",
                moduleName = ":core:domain",
                typeName = "NaturalUnit",
                isEnum = true,
                declarationText = "enum class NaturalUnit",
            ),
            PublicTypeCandidate(
                relativeFilePath = mealDraftPath,
                moduleName = ":meal-ai",
                typeName = "NaturalUnit",
                isEnum = true,
                declarationText = "enum class NaturalUnit",
            ),
            PublicTypeCandidate(
                relativeFilePath = mealDraftPath,
                moduleName = ":meal-ai",
                typeName = "PortionUnit",
                isEnum = true,
                declarationText = "enum class PortionUnit",
            ),
        )

        val report = DomainConceptRegistry.evaluate(entries, candidates, allowlist)
        assertEquals(1, report.violations.size)
        assertTrue(report.violations.single().contains("PortionUnit"))
        assertEquals(listOf(staleKey), report.staleAllowlistEntries)
    }

    @Test
    fun allPublicProductionTypesRespectDomainConceptRegistry() {
        val repoRoot = findRepoRoot()
        val specFile = File(repoRoot, "docs/specs/0001-core-domain.md")
        assertTrue(specFile.isFile, "Expected registry spec at ${specFile.path}")

        val entries = DomainConceptRegistry.parseTable(specFile.readText())
        assertTrue(entries.isNotEmpty(), "Expected non-empty Domain Concepts table in docs/specs/0001-core-domain.md")

        TEMPORARY_VIOLATION_ALLOWLIST.forEach { (key, reason) ->
            assertTrue(
                TASK_ID_PATTERN.containsMatchIn(reason),
                "Allowlist entry '$key' must reference a tracking task ID (e.g. T05.9)",
            )
        }

        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")

        val candidates = collectPublicProductionTypes(repoRoot, scope)
        val report = DomainConceptRegistry.evaluate(entries, candidates, TEMPORARY_VIOLATION_ALLOWLIST)

        assertEquals(
            emptyList(),
            report.violations,
            "Domain concept ownership violations:\n${report.violations.joinToString("\n")}",
        )
        assertEquals(
            emptyList(),
            report.staleAllowlistEntries,
            "Stale temporary allowlist entries (no longer violating; remove them):\n" +
                report.staleAllowlistEntries.joinToString("\n"),
        )
    }

    private fun collectPublicProductionTypes(
        repoRoot: File,
        scope: com.lemonappdev.konsist.api.container.KoScope,
    ): List<PublicTypeCandidate> {
        val rootNormalized = repoRoot.canonicalPath.replace('\\', '/').trimEnd('/') + "/"
        val declarations = scope.classes(includeNested = true) +
            scope.interfaces(includeNested = true) +
            scope.objects(includeNested = true)

        return declarations.mapNotNull { decl ->
            if (!isEffectivelyPublic(decl)) {
                return@mapNotNull null
            }
            val filePath = File(decl.containingFile.path).canonicalPath.replace('\\', '/')
            val relPath = filePath.removePrefix(rootNormalized)
            val moduleName = DomainConceptRegistry.moduleFromRelativePath(relPath)
            PublicTypeCandidate(
                relativeFilePath = relPath,
                moduleName = moduleName,
                typeName = decl.name,
                isEnum = decl is KoClassDeclaration && decl.hasEnumModifier,
                declarationText = decl.text,
            )
        }
    }

    private fun isEffectivelyPublic(declaration: Any): Boolean {
        var current: Any? = declaration
        val visited = mutableSetOf<Any>()
        while (current != null && visited.add(current)) {
            if (current is KoVisibilityModifierProvider && !current.hasPublicOrDefaultModifier) {
                return false
            }
            current = if (current is KoContainingDeclarationProvider) current.containingDeclaration else null
        }
        return true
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

    private companion object {
        val TASK_ID_PATTERN = Regex("""\bT\d+\.\d+\b""")

        // Temporary base-branch violations keyed by (file, type); test fails if any entry stops violating.
        val TEMPORARY_VIOLATION_ALLOWLIST: Map<AllowlistKey, String> = mapOf(
            AllowlistKey(
                "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt",
                "NaturalUnit",
            ) to "T05.9: NaturalUnit moves to :core:domain once T01.6 lands",
            AllowlistKey(
                "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealDraft.kt",
                "MealDraftComponent",
            ) to "T05.9: MealDraftComponent moves to :core:domain once T01.6 lands",
            AllowlistKey(
                "meal-ai/src/commonMain/kotlin/com/ddiary/mealai/MealTools.kt",
                "FoodDefaultsSource",
            ) to "T05.9/T03.12: FoodDefaultsSource moves to :core:domain once T01.6/T03.12 land",
        )
    }
}
