package com.ddiary.arch

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ModuleDependencyCheckTest {

    private val catalog = ModuleCatalog.parse(
        """
        ### 2.2. Module Catalog (KMP vs Android)
        | Module | Level | Target | Component | Runtime role | Allowed project dependencies | Responsibility |
        | :--- | :---: | :---: | :---: | :---: | :--- | :--- |
        | `:core:domain` | A | **KMP** | `C01` | `domain` | `none` | Domain |
        | `:core:data` | A | **KMP** | `C03` | `storage` | `:core:domain` | Storage |
        | `:diary` | A | **KMP** | `C04` | `use-case` | `:core:data`, `:core:domain` | Diary |
        | `:meal-ai` | A | **KMP** | `C05` | `meal-ai` | `:core:domain` | Meal AI |
        | `:meal-ai:openai-compat` | A | **KMP** | `C05` | `llm-adapter` | `:meal-ai`, `:core:domain` | Adapter |
        | `:insights` | B | **KMP** | `C07` | `use-case` | `:core:data`, `:core:domain` | Insights |
        | `:data-f` | F | **KMP** | `C08` | `storage` | `:core:domain` | Level F storage |
        | `:ui-core` | A | **Android** | `C10` | `ui` | `:core:domain` | UI core |
        | `:ui-full` | F | **Android** | `C10` | `ui` | `:ui-core`, `:core:domain` | UI full |
        | `:app-store` | App (A) | **Android** | `C11` | `app` | `Level A` | Store app |
        | `:app-full` | App (A+B+F) | **Android** | `C11` | `app` | `Level A, Level B, Level F` | Full app |
        | `:tools:meal-ai-cli` | Dev | **JVM** | `C05` | `dev` | `:core:domain`, `:meal-ai`, `:meal-ai:openai-compat` | Dev CLI |
        | `:arch-test` | Dev | **JVM** | `C02` | `dev` | `none` | Arch tests |
        ### 2.3. Edition Dependency Rule and Fitness Check
        """.trimIndent(),
    )

    @Test
    fun `fails when an included module is missing from the Section 2_2 catalog`() {
        val graph = mapOf(
            ":core:domain" to emptySet<String>(),
            ":rogue:module" to emptySet(),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        assertTrue(violations.any { ":rogue:module" in it && "missing from" in it }, "Got: $violations")
    }

    @Test
    fun `fails on an unlisted project dependency edge`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":core:data" to setOf(":core:domain"),
            ":meal-ai" to setOf(":core:domain", ":core:data"),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        assertTrue(violations.any { ":meal-ai" in it && ":core:data" in it && "unlisted" in it }, "Got: $violations")
    }

    @Test
    fun `fails on direct Level A or app-store dependency on Level B or Level F`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":core:data" to setOf(":core:domain"),
            ":insights" to setOf(":core:data", ":core:domain"),
            ":data-f" to setOf(":core:domain"),
            ":diary" to setOf(":core:data", ":core:domain", ":insights"),
            ":app-store" to setOf(":core:domain", ":data-f"),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        assertTrue(violations.any { ":diary" in it && ":insights" in it && "Level B" in it }, "Got: $violations")
        assertTrue(violations.any { ":app-store" in it && ":data-f" in it && "Level F" in it }, "Got: $violations")
    }

    @Test
    fun `fails on transitive Level A and app-store dependency on Level B or Level F`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":data-f" to setOf(":core:domain"),
            ":core:data" to setOf(":core:domain", ":data-f"),
            ":diary" to setOf(":core:data", ":core:domain"),
            ":app-store" to setOf(":diary"),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        assertTrue(violations.any { ":diary" in it && ":data-f" in it && "via" in it }, "Got: $violations")
        assertTrue(violations.any { ":app-store" in it && ":data-f" in it && "via" in it }, "Got: $violations")
    }

    @Test
    fun `fails when app-store depends on the full-only ui-full module`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":ui-core" to setOf(":core:domain"),
            ":ui-full" to setOf(":ui-core", ":core:domain"),
            ":app-store" to setOf(":ui-core", ":ui-full"),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        assertTrue(violations.any { ":app-store" in it && ":ui-full" in it && "unlisted" in it }, "Got: $violations")
        assertTrue(violations.any { ":app-store" in it && ":ui-full" in it && "Level F" in it }, "Got: $violations")
    }

    @Test
    fun `fails when any App, A, B, or F module depends on a Dev module`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":core:data" to setOf(":core:domain"),
            ":arch-test" to emptySet(),
            ":tools:meal-ai-cli" to setOf(":core:domain"),
            ":diary" to setOf(":core:data", ":core:domain", ":arch-test"),
            ":insights" to setOf(":core:data", ":core:domain", ":tools:meal-ai-cli"),
            ":data-f" to setOf(":core:domain", ":arch-test"),
            ":app-full" to setOf(":core:domain", ":tools:meal-ai-cli"),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        for (module in listOf(":diary", ":insights", ":data-f", ":app-full")) {
            assertTrue(violations.any { module in it && "Dev" in it }, "Expected Dev violation for $module")
        }
    }

    @Test
    fun `fails when a Dev module reaches Level B or Level F`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":core:data" to setOf(":core:domain"),
            ":insights" to setOf(":core:data", ":core:domain"),
            ":data-f" to setOf(":core:domain"),
            ":tools:meal-ai-cli" to setOf(":core:domain", ":insights", ":data-f"),
        )
        val violations = ModuleDependencyCheck.evaluate(catalog, graph)
        assertTrue(violations.any { ":tools:meal-ai-cli" in it && "Level B" in it }, "Got: $violations")
        assertTrue(violations.any { ":tools:meal-ai-cli" in it && "Level F" in it }, "Got: $violations")
    }

    @Test
    fun `parses module graph snapshot lines produced by Gradle`() {
        val snapshot = """
            :arch-test=
            :core:domain=
            :meal-ai=:core:domain
            :tools:meal-ai-cli=:core:domain,:meal-ai,:meal-ai:openai-compat
        """.trimIndent()
        val parsed = ModuleDependencyCheck.parseGraphSnapshot(snapshot)
        assertEquals(emptySet(), parsed[":arch-test"])
        assertEquals(setOf(":core:domain"), parsed[":meal-ai"])
        assertEquals(setOf(":core:domain", ":meal-ai", ":meal-ai:openai-compat"), parsed[":tools:meal-ai-cli"])
    }

    @Test
    fun `passes for a valid catalog-compliant graph including app-store, app-full, and dev CLI`() {
        val graph = mapOf(
            ":core:domain" to emptySet(),
            ":core:data" to setOf(":core:domain"),
            ":diary" to setOf(":core:data", ":core:domain"),
            ":meal-ai" to setOf(":core:domain"),
            ":meal-ai:openai-compat" to setOf(":meal-ai", ":core:domain"),
            ":insights" to setOf(":core:data", ":core:domain"),
            ":data-f" to setOf(":core:domain"),
            ":ui-core" to setOf(":core:domain"),
            ":ui-full" to setOf(":ui-core", ":core:domain"),
            ":app-store" to setOf(":core:domain", ":core:data", ":diary", ":meal-ai"),
            ":app-full" to setOf(":core:domain", ":core:data", ":diary", ":insights", ":data-f", ":ui-full"),
            ":tools:meal-ai-cli" to setOf(":core:domain", ":meal-ai", ":meal-ai:openai-compat"),
            ":arch-test" to emptySet(),
        )
        assertEquals(emptyList(), ModuleDependencyCheck.evaluate(catalog, graph))
    }

    @Test
    fun `real docs architecture Section 2_2 catalog parses cleanly and is self-consistent`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .first { File(it, "docs/architecture.md").isFile }
        val realCatalog = ModuleCatalog.parse(File(repoRoot, "docs/architecture.md").readText())
        assertTrue(":core:domain" in realCatalog && ":arch-test" in realCatalog && ":tools:meal-ai-cli" in realCatalog)
        val declaredGraph = realCatalog.mapValues { (_, entry) ->
            ModuleDependencyCheck.expandAllowedDependencies(entry, realCatalog)
        }
        assertEquals(emptyList(), ModuleDependencyCheck.evaluate(realCatalog, declaredGraph))
    }
}
