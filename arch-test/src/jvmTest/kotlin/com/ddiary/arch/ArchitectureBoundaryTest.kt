package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import com.lemonappdev.konsist.api.verify.assertTrue as assertKonsistTrue
import kotlin.test.Test
import kotlin.test.assertTrue

/** Architectural boundary fitness tests enforced by Konsist (see docs/architecture.md Section 6). */
class ArchitectureBoundaryTest {
    @Test
    fun coreCommonImportsOnlyKotlinAndCommonPackages() {
        val scope = requireNonEmptyMainScope("core/common")

        scope.files.assertKonsistTrue(
            additionalMessage = ":core:common main code may only import kotlin.* and com.ddiary.common.*",
        ) { file ->
            hasOnlyAllowedImports(file.text, ALLOWED_CORE_COMMON_IMPORT_PREFIXES)
        }
    }

    @Test
    fun coreCommonUsesNoRandomOrSystemClock() {
        val scope = requireNonEmptyMainScope("core/common")

        scope.files.assertKonsistTrue(
            additionalMessage = ":core:common main code must not use kotlin.random.* or system clock APIs",
        ) { file ->
            file.hasNoForbiddenReferences(FORBIDDEN_CORE_TIME_OR_RANDOM)
        }
    }

    @Test
    fun coreDomainImportsOnlyKotlinCommonAndDomainPackages() {
        val scope = requireNonEmptyMainScope("core/domain")

        scope.files.assertKonsistTrue(
            additionalMessage = ":core:domain main code may only import " +
                "kotlin.*, com.ddiary.common.*, and com.ddiary.domain.*",
        ) { file ->
            hasOnlyAllowedImports(file.text, ALLOWED_CORE_DOMAIN_IMPORT_PREFIXES)
        }
    }

    @Test
    fun coreDomainUsesNoRandomOrSystemClock() {
        val scope = requireNonEmptyMainScope("core/domain")

        scope.files.assertKonsistTrue(
            additionalMessage = ":core:domain main code must not use kotlin.random.* or system clock APIs",
        ) { file ->
            file.hasNoForbiddenReferences(FORBIDDEN_CORE_TIME_OR_RANDOM)
        }
    }

    @Test
    fun diaryImportsOnlyKotlinCoroutinesAndCorePackages() {
        val scope = requireNonEmptyMainScope("diary")

        scope.files.assertKonsistTrue(
            additionalMessage = ":diary main code may only import kotlin.*, kotlinx.coroutines.*, " +
                "com.ddiary.common.*, com.ddiary.domain.*, and com.ddiary.diary.*",
        ) { file ->
            hasOnlyAllowedImports(file.text, ALLOWED_DIARY_IMPORT_PREFIXES)
        }
    }

    @Test
    fun diaryUsesNoRandomOrSystemClock() {
        val scope = requireNonEmptyMainScope("diary")

        scope.files.assertKonsistTrue(
            additionalMessage = ":diary main code must not use kotlin.random.* or system clock APIs",
        ) { file ->
            file.hasNoForbiddenReferences(FORBIDDEN_CORE_TIME_OR_RANDOM)
        }
    }

    @Test
    fun bomPrefixedFileCannotHideADisallowedImport() {
        val bom = "\uFEFF"
        val disallowed = bom + "import android.content.Context\n"
        val allowed = bom + "import kotlin.coroutines.cancellation.CancellationException\n"

        assertTrue(!hasOnlyAllowedImports(disallowed, ALLOWED_DIARY_IMPORT_PREFIXES))
        assertTrue(hasOnlyAllowedImports(allowed, ALLOWED_DIARY_IMPORT_PREFIXES))
    }

    @Test
    fun bomPrefixedImportCannotHideTheSuppressBan() {
        val bomPrefixed = "\uFEFFimport kotlin.Suppress\n"

        assertTrue(hasForbiddenSuppressImport(bomPrefixed))
    }

    @Test
    fun llmImportsNoProviderSdksOrHttpClients() {
        val scope = requireNonEmptyMainScope("llm")

        scope.files.assertKonsistTrue(
            additionalMessage = ":llm port code must not import LLM provider SDKs or HTTP clients",
        ) { file ->
            file.hasNoForbiddenReferences(FORBIDDEN_MEAL_AI_PORT_PREFIXES)
        }
    }

    @Test
    fun llmImportsNoCoreDomainTypes() {
        val scope = requireNonEmptyMainScope("llm")

        scope.files.assertKonsistTrue(
            additionalMessage = ":llm main code must not import com.ddiary.domain.* (see ADR 0007)",
        ) { file ->
            file.hasNoForbiddenReferences(listOf("com.ddiary.domain."))
        }
    }

    @Test
    fun mealAiPortImportsNoProviderSdksOrHttpClients() {
        val scope = requireNonEmptyMainScope("meal-ai")

        scope.files.assertKonsistTrue(
            additionalMessage = ":meal-ai port code must not import LLM provider SDKs or HTTP clients",
        ) { file ->
            file.hasNoForbiddenReferences(FORBIDDEN_MEAL_AI_PORT_PREFIXES)
        }
    }

    @Test
    fun uiCoreImportsOnlyAllowedPackages() {
        val scope = requireNonEmptyMainScope("ui-core")

        scope.files.assertKonsistTrue(
            additionalMessage = ":ui-core main code may only import kotlin.*, java.*, android.*, androidx.*, " +
                "kotlinx.coroutines.*, com.ddiary.common.*, com.ddiary.domain.*, com.ddiary.diary.*, " +
                "com.ddiary.mealai.*, " +
                "and com.ddiary.ui.*",
        ) { file ->
            hasOnlyAllowedImports(file.text, ALLOWED_UI_CORE_IMPORT_PREFIXES)
        }
    }

    @Test
    fun uiCoreUsesNoStorageLevelBFOrSystemZone() {
        val scope = requireNonEmptyMainScope("ui-core")

        scope.files.assertKonsistTrue(
            additionalMessage = ":ui-core main code must not reach storage or Level B/F modules, " +
                "SQLDelight/SQLite, platform or ingestion adapters, or the system zone/clock",
        ) { file ->
            file.hasNoForbiddenReferences(FORBIDDEN_UI_CORE_REFERENCES)
        }
    }

    @Test
    fun noKotlinFileUsesSuppressAnnotations() {
        val scope = Konsist.scopeFromProject()
        assertTrue(
            scope.files.isNotEmpty(),
            "Expected non-empty Kotlin project scope so the suppress-annotation rule cannot vacuously pass",
        )

        scope.files.assertKonsistTrue(
            additionalMessage = "Kotlin files must not use Suppress or SuppressWarnings annotations (see AGENTS.md)",
        ) { file ->
            !FORBIDDEN_SUPPRESS_ANNOTATION_PATTERN.containsMatchIn(file.text) &&
                !hasForbiddenSuppressImport(file.text)
        }
    }

    private fun requireNonEmptyMainScope(moduleName: String): KoScope {
        val scope = Konsist.scopeFromProduction(moduleName = moduleName)
        assertTrue(
            scope.files.isNotEmpty(),
            "Expected non-empty main Kotlin scope for module '$moduleName' so boundary rules cannot vacuously pass",
        )
        return scope
    }

    private fun KoFileDeclaration.hasNoForbiddenReferences(forbiddenPrefixes: List<String>): Boolean {
        val normalized = SourceText.normalized(text)
        val hasForbiddenImport = SourceText.imports(normalized).any { import ->
            forbiddenPrefixes.any { prefix -> import.startsWith(prefix) }
        }
        val hasForbiddenText = forbiddenPrefixes.any { prefix -> normalized.contains(prefix) }
        return !hasForbiddenImport && !hasForbiddenText
    }

    internal fun hasOnlyAllowedImports(source: String, allowedPrefixes: List<String>): Boolean =
        SourceText.imports(source).all { import -> allowedPrefixes.any { prefix -> import.startsWith(prefix) } }

    internal fun hasForbiddenSuppressImport(source: String): Boolean =
        SourceText.imports(source).any { import -> import in FORBIDDEN_SUPPRESS_IMPORTS }

    private companion object {
        val ALLOWED_CORE_COMMON_IMPORT_PREFIXES = listOf(
            "kotlin.",
            "com.ddiary.common.",
        )

        val ALLOWED_CORE_DOMAIN_IMPORT_PREFIXES = listOf(
            "kotlin.",
            "com.ddiary.common.",
            "com.ddiary.domain.",
        )

        val ALLOWED_DIARY_IMPORT_PREFIXES = listOf(
            "kotlin.",
            "kotlinx.coroutines.",
            "com.ddiary.common.",
            "com.ddiary.domain.",
            "com.ddiary.diary.",
        )

        val ALLOWED_UI_CORE_IMPORT_PREFIXES = listOf(
            "kotlin.",
            "java.",
            "android.",
            "androidx.",
            "kotlinx.coroutines.",
            "com.ddiary.common.",
            "com.ddiary.domain.",
            "com.ddiary.diary.",
            "com.ddiary.mealai.",
            "com.ddiary.ui.",
        )

        val FORBIDDEN_UI_CORE_REFERENCES = listOf(
            "com.ddiary.data.",
            "com.ddiary.insights.",
            "com.ddiary.model.",
            "com.ddiary.forecast.",
            "com.ddiary.dataf.",
            "com.ddiary.calibration.",
            "com.ddiary.cgm.",
            "com.ddiary.platform.",
            "com.ddiary.ingest.",
            "app.cash.sqldelight.",
            "org.sqlite.",
            "TimeZone.getDefault",
            "ZoneId.systemDefault",
            "System.currentTimeMillis",
            "System.nanoTime",
            "Instant.now",
            "LocalDateTime.now",
            "LocalDate.now",
            "Clock.system",
        )

        val FORBIDDEN_CORE_TIME_OR_RANDOM = listOf(
            "kotlin.random.",
            "java.time.",
            "java.util.Date",
            "System.currentTimeMillis",
            "System.nanoTime",
            "kotlin.time.Clock",
            "kotlinx.datetime.Clock",
            "java.util.UUID",
            "kotlin.uuid.",
        )

        val FORBIDDEN_MEAL_AI_PORT_PREFIXES = listOf(
            "com.google.ai.",
            "com.google.genai.",
            "com.openai.",
            "com.aallam.openai.",
            "com.anthropic.",
            "io.ktor.",
            "okhttp3.",
            "retrofit2.",
            "java.net.http.",
        )

        val FORBIDDEN_SUPPRESS_IMPORTS = setOf(
            "kotlin.Suppress",
            "java.lang.SuppressWarnings",
        )

        val FORBIDDEN_SUPPRESS_ANNOTATION_PATTERN = Regex(
            """@\s*(?:[a-z]+\s*:\s*)?(?:(?:kotlin|java\.lang)\s*\.\s*)?(?:Suppress|SuppressWarnings)\b""",
        )
    }
}
