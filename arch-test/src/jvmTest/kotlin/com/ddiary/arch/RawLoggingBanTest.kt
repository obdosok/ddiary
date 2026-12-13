package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Enforces the ban on raw console/Android logging in production Kotlin sources (T02.14),
 * extended to `printStackTrace()` and `java.util.logging` so every log path goes through the
 * `Logger` port (ADR 0008 Decision 1, T01.16).
 *
 * See AGENTS.md ("Local-First & Secure Storage") and docs/security/threat-model.md.
 */
class RawLoggingBanTest {
    @Test
    fun detectsBannedRawLoggingCallsAndReferences() {
        val cases = listOf(
            "println call" to "fun f() { println(\"hi\") }",
            "println ref" to "val sink: (String) -> Unit = ::println",
            "qualified println" to "fun f() { kotlin.io.println(\"hi\") }",
            "print call" to "fun f() { print(\"hi\") }",
            "print ref" to "val sink: (String) -> Unit = ::print",
            "System.out" to "fun f() { System.out.println(\"hi\") }",
            "System.err" to "fun f() { System.err.write(1) }",
            "qualified System.out" to "fun f() { java.lang.System.out.flush() }",
            "android.util.Log qualified" to "fun f() { android.util.Log.d(\"tag\", \"msg\") }",
            "printStackTrace call" to "fun f(e: Throwable) { e.printStackTrace() }",
            "printStackTrace ref" to "val sink: (Throwable) -> Unit = Throwable::printStackTrace",
            "java.util.logging qualified" to "fun f() { java.util.logging.Logger.getLogger(\"x\") }",
        )
        for ((label, source) in cases) {
            val hits = RawLoggingBan.findViolations(imports = emptyList(), sourceText = source)
            assertTrue(hits.isNotEmpty(), "Expected raw-logging violation for '$label' in: $source")
        }
    }

    @Test
    fun detectsBannedRawLoggingImports() {
        val importCases = listOf(
            listOf("android.util.Log"),
            listOf("android.util.Log.d"),
            listOf("kotlin.io.println"),
            listOf("kotlin.io.print"),
            listOf("java.util.logging.Logger"),
            listOf("java.util.logging.Level"),
        )
        for (imports in importCases) {
            val hits = RawLoggingBan.findViolations(imports = imports, sourceText = "fun f() = Unit")
            assertTrue(hits.isNotEmpty(), "Expected raw-logging violation for imports: $imports")
        }
    }

    @Test
    fun ignoresSafeIdentifiersCommentsAndStringLiterals() {
        val safeSource = """
            package com.ddiary.sample
            // Never call println("secret"), e.printStackTrace(), or java.util.logging.Logger
            /* print("x"), ::println, ::print, System.err, ::printStackTrace */
            val doc = "println(x) ::println System.out android.util.Log printStackTrace() java.util.logging"
            val raw = ""${'"'}
                println("multiline")
                System.err.println("multiline")
            ""${'"'}
            fun fingerprint(x: String): String = x
            fun blueprint(x: String): String = fingerprint(x)
            fun callMember(writer: Any) = writer.toString()
            fun ok(e: Throwable) = e.message
        """.trimIndent()

        val hits = RawLoggingBan.findViolations(imports = listOf("kotlin.math.roundToInt"), sourceText = safeSource)
        assertEquals(emptyList(), hits, "Expected no violations for safe code, got: $hits")
    }

    @Test
    fun evaluateAllowsAllowlistedHitAndRejectsUnallowlistedHit() {
        val allowlist = mapOf(
            "tools/meal-ai-cli/src/main/kotlin/com/ddiary/mealai/cli/MealAiCli.kt" to
                "CLI stdout wiring; ADR 0006 / spec 0002",
        )
        val allowlistedFile = ProductionSourceFile(
            path = """C:\work\ddiary\tools\meal-ai-cli\src\main\kotlin\com\ddiary\mealai\cli\MealAiCli.kt""",
            imports = emptyList(),
            sourceText = "fun main() { val out = ::println }",
        )
        val cleanFile = ProductionSourceFile(
            path = "core/domain/src/commonMain/kotlin/com/ddiary/domain/Clean.kt",
            imports = emptyList(),
            sourceText = "fun ok() = 42",
        )
        assertEquals(emptyList(), RawLoggingBan.evaluate(listOf(allowlistedFile, cleanFile), allowlist))

        val unallowlistedFile = ProductionSourceFile(
            path = "core/domain/src/commonMain/kotlin/com/ddiary/domain/Sample.kt",
            imports = emptyList(),
            sourceText = "fun log() { println(\"leak\") }",
        )
        val violations = RawLoggingBan.evaluate(listOf(allowlistedFile, cleanFile, unallowlistedFile), allowlist)
        assertEquals(1, violations.size, "Got: $violations")
        assertTrue("Sample.kt" in violations.single() && "println(...)" in violations.single())
    }

    @Test
    fun evaluateFailsOnStaleAllowlistEntryAndBlankReason() {
        val allowlist = mapOf(
            "tools/meal-ai-cli/src/main/kotlin/com/ddiary/mealai/cli/MealAiCli.kt" to
                "CLI stdout wiring; ADR 0006 / spec 0002",
        )
        val cleanAllowlistedFile = ProductionSourceFile(
            path = "tools/meal-ai-cli/src/main/kotlin/com/ddiary/mealai/cli/MealAiCli.kt",
            imports = emptyList(),
            sourceText = "fun main() = Unit",
        )
        val staleNoHit = RawLoggingBan.evaluate(listOf(cleanAllowlistedFile), allowlist)
        assertEquals(1, staleNoHit.size, "Expected stale allowlist failure when file has no hit; got: $staleNoHit")
        assertTrue("stale" in staleNoHit.single().lowercase() && "MealAiCli.kt" in staleNoHit.single())

        val staleMissingFile = RawLoggingBan.evaluate(emptyList(), allowlist)
        assertEquals(
            1,
            staleMissingFile.size,
            "Expected stale allowlist failure when file is absent; got: $staleMissingFile",
        )
        assertTrue("stale" in staleMissingFile.single().lowercase() && "MealAiCli.kt" in staleMissingFile.single())

        val blankReason = RawLoggingBan.evaluate(
            files = listOf(
                ProductionSourceFile("a/B.kt", emptyList(), "fun f() { println(1) }"),
            ),
            allowlist = mapOf("a/B.kt" to "   "),
        )
        assertEquals(1, blankReason.size, "Expected failure for blank allowlist reason; got: $blankReason")
        assertTrue("reason" in blankReason.single().lowercase())
    }

    @Test
    fun allProductionSourcesBanRawLogging() {
        val scope = Konsist.scopeFromProduction()
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty production Kotlin scope")

        val files = scope.files.map { file ->
            ProductionSourceFile(
                path = file.path,
                imports = SourceText.imports(file.text),
                sourceText = SourceText.normalized(file.text),
            )
        }

        val violations = RawLoggingBan.evaluate(files, RAW_LOGGING_ALLOWLIST)
        assertEquals(
            emptyList(),
            violations,
            "Raw logging ban failed (${violations.size} violation(s)):\n${violations.joinToString("\n")}",
        )
    }

    @Test
    fun bomPrefixedImportCannotHideRawLogging() {
        val bomPrefixed = "\uFEFFpackage a.b\n\nimport android.util.Log\n\nfun f() { Log.d(\"tag\", \"message\") }\n"
        val file = ProductionSourceFile(
            path = "a/B.kt",
            imports = SourceText.imports(bomPrefixed),
            sourceText = SourceText.normalized(bomPrefixed),
        )

        val violations = RawLoggingBan.evaluate(listOf(file), emptyMap())

        assertEquals(1, violations.size, "Got: $violations")
    }

    private companion object {
        // Owner-approved (2026-12-11) raw-stdout allowlist (path suffix -> spec-linked reason).
        val RAW_LOGGING_ALLOWLIST: Map<String, String> = mapOf(
            "tools/meal-ai-cli/src/main/kotlin/com/ddiary/mealai/cli/MealAiCli.kt" to
                "Developer CLI stdout wiring (::println) for live meal-analysis runner (ADR 0006 / spec 0002)",
        )
    }
}

internal data class ProductionSourceFile(
    val path: String,
    val imports: List<String>,
    val sourceText: String,
)

internal object RawLoggingBan {
    private val COMMENTS_AND_STRINGS = Regex(
        """/\*[\s\S]*?\*/|//[^\r\n]*|\x22{3}[\s\S]*?\x22{3}|\x22(?:\\.|[^\x22\\])*\x22""",
    )

    private val BANNED_CODE_PATTERNS: List<Pair<String, Regex>> = listOf(
        "println(...)" to Regex("""(?<![A-Za-z0-9_.])(?:kotlin\.io\.)?println\s*\("""),
        "::println" to Regex("""::\s*println\b"""),
        "print(...)" to Regex("""(?<![A-Za-z0-9_.])(?:kotlin\.io\.)?print\s*\("""),
        "::print" to Regex("""::\s*print\b"""),
        "System.out" to Regex("""(?<![A-Za-z0-9_.])(?:java\.lang\.)?System\s*\.\s*out\b"""),
        "System.err" to Regex("""(?<![A-Za-z0-9_.])(?:java\.lang\.)?System\s*\.\s*err\b"""),
        "android.util.Log" to Regex("""(?<![A-Za-z0-9_.])android\.util\.Log\b"""),
        "printStackTrace(...)" to Regex("""(?<![A-Za-z0-9_])printStackTrace\s*\("""),
        "::printStackTrace" to Regex("""::\s*printStackTrace\b"""),
        "java.util.logging" to Regex("""(?<![A-Za-z0-9_.])java\.util\.logging\b"""),
    )

    fun evaluate(
        files: List<ProductionSourceFile>,
        allowlist: Map<String, String>,
    ): List<String> = buildList {
        allowlist.forEach { (suffix, reason) ->
            if (reason.isBlank()) {
                add("Allowlist entry '$suffix' must include a spec-linked reason.")
            }
        }

        val matchedAllowlist = mutableSetOf<String>()
        for (file in files) {
            val hits = findViolations(file.imports, file.sourceText)
            if (hits.isEmpty()) continue
            val normalizedPath = file.path.replace('\\', '/')
            val matched = allowlist.keys.filter { matchesPathSuffix(normalizedPath, it) }
            if (matched.isNotEmpty()) {
                matchedAllowlist.addAll(matched)
            } else {
                add("Raw logging forbidden in main source '$normalizedPath': ${hits.joinToString(", ")}")
            }
        }

        allowlist.keys
            .filterNot { it in matchedAllowlist }
            .forEach { suffix ->
                add(
                    "Stale raw-logging allowlist entry '$suffix': " +
                        "no matching production file triggers a raw-logging hit.",
                )
            }
    }

    fun findViolations(imports: List<String>, sourceText: String): List<String> {
        val importHits = imports.filter(::isBannedImport).map { "import $it" }
        val stripped = stripNonCode(sourceText)
        val codeHits = BANNED_CODE_PATTERNS
            .filter { (_, pattern) -> pattern.containsMatchIn(stripped) }
            .map { (label, _) -> label }
        return importHits + codeHits
    }

    private fun matchesPathSuffix(normalizedPath: String, suffix: String): Boolean =
        normalizedPath == suffix || normalizedPath.endsWith("/$suffix")

    private fun isBannedImport(imp: String): Boolean =
        imp == "android.util.Log" ||
            imp.startsWith("android.util.Log.") ||
            imp == "kotlin.io.println" ||
            imp == "kotlin.io.print" ||
            imp.startsWith("java.util.logging")

    private fun stripNonCode(source: String): String =
        COMMENTS_AND_STRINGS.replace(source, " ")
            .lineSequence()
            .filterNot { it.trimStart().let { line -> line.startsWith("package ") || line.startsWith("import ") } }
            .joinToString("\n")
}
