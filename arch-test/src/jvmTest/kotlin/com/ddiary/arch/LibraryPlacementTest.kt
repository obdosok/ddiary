package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Enforces `docs/architecture.md` Section 6 `### Library Placement Rules` via Section 2.2 Module Catalog (T02.24). */
class LibraryPlacementTest {
    private val sampleArchitectureMarkdown = """
        ### 2.2. Module Catalog (KMP vs Android)
        | Module | Level | Target | Component | Runtime role | Allowed project dependencies | Responsibility |
        | :--- | :---: | :---: | :---: | :---: | :--- | :--- |
        | `:core:domain` | A | **KMP** | `C01` | `domain` | `none` | Domain |
        | `:core:data` | A | **KMP** | `C03` | `storage` | `:core:domain` | Storage |
        | `:meal-ai` | A | **KMP** | `C05` | `meal-ai` | `:core:domain` | Meal AI |
        | `:meal-ai:openai-compat` | A | **KMP** | `C05` | `llm-adapter` | `:meal-ai`, `:core:domain` | Adapter |
        | `:ui-core` | A | **Android** | `C10` | `ui` | `:diary`, `:meal-ai`, `:core:domain` | UI |
        | `:platform:widget` | A | **Android** | `C11` | `widget` | `:ui-core`, `:core:data`, `:core:domain` | Widget |
        | `:data-f` | F | **KMP** | `C08` | `storage` | `:core:domain` | Level F storage |
        | `:app-store` | App (A) | **Android** | `C11` | `app` | `Level A` | Store app |
        | `:tools:meal-ai-cli` | Dev | **JVM** | `C05` | `dev` | `:core:domain`, `:meal-ai`, `:meal-ai:openai-compat` | CLI |

        ### 2.3. Edition Dependency Rule and Fitness Check
        ## 6. UI and Verification Strategy
        ### Library Placement Rules
        | Rule | Package prefixes | Allowed modules / selector |
        | :--- | :--- | :--- |
        | SQLDelight & SQLite drivers | `app.cash.sqldelight.`, `org.sqlite.`, `android.database.sqlite.` | `:core:data`, `:data-f` |
        | Ktor HTTP | `io.ktor.` | `:meal-ai:openai-compat`, `:tools:meal-ai-cli` |
        | Android & Compose SDK | `android.`, `androidx.compose.` | `Target = Android or SourceSet = androidMain` |
        | UI database, driver & adapter isolation | `app.cash.sqldelight.`, `org.sqlite.`, `android.database.sqlite.`, `com.ddiary.ingest.`, `com.ddiary.mealai.openaicompat.`, `com.ddiary.platform.`, `com.ddiary.cgm.` | `Role != ui` |
        ## 7. Open Questions
    """.trimIndent()

    private val sampleCatalog = ModuleCatalog.parse(sampleArchitectureMarkdown)
    private val sampleRules = LibraryPlacement.parseRules(sampleArchitectureMarkdown)

    @Test
    fun parsesLibraryPlacementRulesTableFromArchitectureMarkdown() {
        assertEquals(4, sampleRules.size)
        assertEquals(ModuleSelector.ExplicitModules(setOf(":core:data", ":data-f")), sampleRules[0].selector)
        assertEquals(
            listOf("app.cash.sqldelight.", "org.sqlite.", "android.database.sqlite."),
            sampleRules[0].packagePrefixes,
        )
        assertEquals(
            ModuleSelector.ExplicitModules(setOf(":meal-ai:openai-compat", ":tools:meal-ai-cli")),
            sampleRules[1].selector,
        )
        assertEquals(
            ModuleSelector.AnyOf(
                listOf(
                    ModuleSelector.CatalogPredicate(CatalogProperty.TARGET, negated = false, expectedValue = "Android"),
                    ModuleSelector.CatalogPredicate(
                        CatalogProperty.SOURCE_SET,
                        negated = false,
                        expectedValue = "androidMain",
                    ),
                ),
            ),
            sampleRules[2].selector,
        )
        assertEquals(
            ModuleSelector.CatalogPredicate(CatalogProperty.ROLE, negated = true, expectedValue = "ui"),
            sampleRules[3].selector,
        )
    }

    @Test
    fun rejectsUnrecognizedSelectorSyntaxInPlacementRulesTable() {
        val sample = """
            ### Library Placement Rules
            | Rule | Package prefixes | Allowed modules / selector |
            | :--- | :--- | :--- |
            | Bad rule | `io.ktor.` | `Level = A` |
        """.trimIndent()
        assertFailsWith<IllegalArgumentException> { LibraryPlacement.parseRules(sample) }
    }

    @Test
    fun sqlDelightAndSqliteDriversAllowedOnlyInCoreDataAndDataF() {
        val allowed = listOf(
            sourceFile(":core:data", "app.cash.sqldelight.db.SqlDriver", "org.sqlite.JDBC"),
            sourceFile(":data-f", "app.cash.sqldelight.db.SqlDriver"),
        )
        assertEquals(emptyList(), LibraryPlacement.evaluate(sampleRules, sampleCatalog, allowed))

        val disallowed = listOf(
            sourceFile(":core:domain", "app.cash.sqldelight.db.SqlDriver"),
            sourceFile(":platform:widget", "android.database.sqlite.SQLiteDatabase", "org.sqlite.JDBC"),
        )
        val violations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, disallowed)
        assertTrue(violations.any { ":core:domain" in it && "app.cash.sqldelight." in it }, "Got: $violations")
        assertTrue(violations.any { ":platform:widget" in it && "android.database.sqlite." in it }, "Got: $violations")
        assertTrue(violations.any { ":platform:widget" in it && "org.sqlite." in it }, "Got: $violations")
    }

    @Test
    fun ktorAllowedOnlyInDeclaredHttpModules() {
        val allowed = listOf(
            sourceFile(":meal-ai:openai-compat", "io.ktor.client.HttpClient"),
            sourceFile(":tools:meal-ai-cli", "io.ktor.client.engine.cio.CIO"),
        )
        assertEquals(emptyList(), LibraryPlacement.evaluate(sampleRules, sampleCatalog, allowed))

        val violations = LibraryPlacement.evaluate(
            sampleRules,
            sampleCatalog,
            listOf(sourceFile(":meal-ai", "io.ktor.client.HttpClient")),
        )
        assertEquals(1, violations.size, "Got: $violations")
        assertTrue(":meal-ai" in violations.single() && "io.ktor." in violations.single())
    }

    @Test
    fun androidAndComposeAllowedOnlyInAndroidTargetsOrAndroidMainSourceSets() {
        val allowed = listOf(sourceFile(":ui-core", "android.content.Context", "androidx.compose.runtime.Composable"))
        assertEquals(emptyList(), LibraryPlacement.evaluate(sampleRules, sampleCatalog, allowed))

        val disallowed = listOf(
            sourceFile(":core:domain", "android.util.Log"),
            sourceFile(":tools:meal-ai-cli", "androidx.compose.ui.Modifier"),
        )
        val violations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, disallowed)
        assertTrue(violations.any { ":core:domain" in it && "android." in it }, "Got: $violations")
        assertTrue(violations.any { ":tools:meal-ai-cli" in it && "androidx.compose." in it }, "Got: $violations")
    }

    @Test
    fun androidImportsAllowedInAndroidMainOfKmpModules() {
        val allowedAndroidMain = sourceFile(":core:data", "android.content.Context", sourceSet = "androidMain")
        assertEquals(emptyList(), LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(allowedAndroidMain)))

        val commonMainLeak = sourceFile(":core:data", "android.content.Context")
        val violations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(commonMainLeak))
        assertTrue(violations.any { ":core:data" in it && "android." in it }, "Got: $violations")
    }

    @Test
    fun bomPrefixedFileCannotHideAPlacementViolation() {
        val bomPrefixed = "\uFEFFpackage com.ddiary.data\n\nimport android.content.Context\n"
        val file = SourceFileImports(
            relativeFilePath = "core/data/src/commonMain/kotlin/Foo.kt",
            moduleName = ":core:data",
            imports = SourceText.imports(bomPrefixed),
            sourceSet = "commonMain",
            sourceText = SourceText.normalized(bomPrefixed),
        )

        val violations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(file))

        assertTrue(violations.any { ":core:data" in it && "android." in it }, "Got: $violations")
    }

    @Test
    fun uiModulesCannotImportDatabaseDriversOrAdapters() {
        val allowedApp = listOf(
            sourceFile(
                ":app-store",
                "com.ddiary.ingest.localevents.LocalEventsSource",
                "com.ddiary.mealai.openaicompat.OpenAiCompatLlmClient",
                "com.ddiary.platform.keystore.AndroidSecretStore",
            ),
        )
        assertEquals(emptyList(), LibraryPlacement.evaluate(sampleRules, sampleCatalog, allowedApp))

        val disallowedUi = sourceFile(
            ":ui-core",
            "app.cash.sqldelight.db.SqlDriver",
            "org.sqlite.JDBC",
            "android.database.sqlite.SQLiteDatabase",
            "com.ddiary.ingest.nightscout.NightscoutSource",
            "com.ddiary.mealai.openaicompat.OpenAiCompatLlmClient",
            "com.ddiary.platform.keystore.AndroidSecretStore",
            "com.ddiary.cgm.direct.BleSensor",
        )
        val violations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(disallowedUi))
        val expectedPrefixes = listOf(
            "app.cash.sqldelight.",
            "org.sqlite.",
            "android.database.sqlite.",
            "com.ddiary.ingest.",
            "com.ddiary.mealai.openaicompat.",
            "com.ddiary.platform.",
            "com.ddiary.cgm.",
        )
        for (prefix in expectedPrefixes) {
            assertTrue(
                violations.any { ":ui-core" in it && "UI database, driver & adapter isolation" in it && prefix in it },
                "Expected UI isolation violation for $prefix; got: $violations",
            )
        }
    }

    @Test
    fun detectsFullyQualifiedReferencesWithoutFalsePositivesInCommentsOrStrings() {
        val commentAndStringOnly = sourceFile(
            ":meal-ai",
            source = """
                package com.ddiary.mealai
                // Never use io.ktor.client.HttpClient directly here.
                /* Also forbid android.content.Context */
                val note = "io.ktor.client.HttpClient is adapter-only"
            """.trimIndent(),
        )
        assertEquals(emptyList(), LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(commentAndStringOnly)))

        val qualifiedCall = sourceFile(
            ":meal-ai",
            source = "package com.ddiary.mealai\nfun f() = io.ktor.client.HttpClient()",
        )
        val violations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(qualifiedCall))
        assertEquals(1, violations.size, "Got: $violations")
        assertTrue(":meal-ai" in violations.single() && "io.ktor." in violations.single())
    }

    @Test
    fun failsWhenSourceModuleOrRuleModuleIsMissingFromCatalog() {
        val sourceViolations = LibraryPlacement.evaluate(sampleRules, sampleCatalog, listOf(sourceFile(":rogue")))
        assertTrue(sourceViolations.any { ":rogue" in it && "missing from" in it }, "Got: $sourceViolations")

        val rulesWithTypo = listOf(
            LibraryPlacementRule("Typo", listOf("io.ktor."), ModuleSelector.ExplicitModules(setOf(":no:mod"))),
        )
        val ruleViolations = LibraryPlacement.validateRulesAgainstCatalog(rulesWithTypo, sampleCatalog)
        assertTrue(ruleViolations.any { ":no:mod" in it }, "Got: $ruleViolations")
    }

    @Test
    fun allProductionSourcesRespectLibraryPlacementRules() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .first { File(it, "docs/architecture.md").isFile }
        val architectureMarkdown = File(repoRoot, "docs/architecture.md").readText()

        val catalog = ModuleCatalog.parse(architectureMarkdown)
        assertTrue(catalog.isNotEmpty(), "Expected non-empty Section 2.2 Module Catalog in docs/architecture.md")

        val rules = LibraryPlacement.parseRules(architectureMarkdown)
        assertTrue(rules.isNotEmpty(), "Expected non-empty Section 6 Library Placement Rules in docs/architecture.md")

        val ruleCatalogViolations = LibraryPlacement.validateRulesAgainstCatalog(rules, catalog)
        assertEquals(emptyList(), ruleCatalogViolations, "Invalid rule module refs: $ruleCatalogViolations")

        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")

        val rootNormalized = repoRoot.canonicalPath.replace('\\', '/').trimEnd('/') + "/"
        val files = scope.files.map { file ->
            val relPath = File(file.path).canonicalPath.replace('\\', '/').removePrefix(rootNormalized)
            SourceFileImports(
                relativeFilePath = relPath,
                moduleName = DomainConceptRegistry.moduleFromRelativePath(relPath),
                imports = SourceText.imports(file.text),
                sourceSet = LibraryPlacement.sourceSetFromRelativePath(relPath),
                sourceText = SourceText.normalized(file.text),
            )
        }

        val violations = LibraryPlacement.evaluate(rules, catalog, files)
        assertEquals(emptyList(), violations, "Library placement violations:\n${violations.joinToString("\n")}")
    }

    private fun sourceFile(
        module: String,
        vararg imports: String,
        source: String = "",
        sourceSet: String = "commonMain",
    ): SourceFileImports =
        SourceFileImports(
            relativeFilePath = "${module.trimStart(':').replace(':', '/')}/src/$sourceSet/kotlin/Sample.kt",
            moduleName = module,
            imports = imports.toList(),
            sourceSet = sourceSet,
            sourceText = source,
        )
}
