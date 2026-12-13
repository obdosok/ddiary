package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Rejects glucose-meaning decimal literals in `:ui-core` main sources (T01.17, T10.1).
 *
 * The plausible-range bounds and the mg/dL-per-mmol/L factor belong to `:core:domain`; the UI reads
 * them from there instead of copying a second number (docs/specs/0006-ui-core.md).
 */
class UiCoreGlucoseLiteralTest {
    @Test
    fun detectsEachBannedGlucoseLiteralForm() {
        val source = """
            package com.ddiary.ui.sample
            val factor = 18.0182
            val min = 30.0
            val max = 500.0
            val mmolMin = 1.7
            val mmolMax = 27.7
            val exact = 27.75
        """.trimIndent()

        assertEquals(
            listOf("18.0182", "30.0", "500.0", "1.7", "27.7", "27.75"),
            GlucoseLiteralScanner.findBannedLiterals(source),
        )
    }

    @Test
    fun doesNotFlagLongerDecimalsThatOnlyContainABannedForm() {
        val source = """
            package com.ddiary.ui.sample
            val a = 130.0
            val b = 130.05
            val c = 21.7
            val d = 127.7
            val e = 118.0182
            val f = 1500.0
        """.trimIndent()

        assertEquals(emptyList(), GlucoseLiteralScanner.findBannedLiterals(source))
    }

    @Test
    fun ignoresBannedFormsInCommentsAndStringLiterals() {
        val source = "package com.ddiary.ui.sample\n" +
            "// 30.0 and 500.0 appear in this comment only.\n" +
            "/* 18.0182, 1.7, 27.7, 27.75 */\n" +
            "val label = \"30.0–500.0 mg/dL\"\n" +
            "val raw = \"\"\"1.7–27.7 mmol/L\"\"\"\n"

        assertEquals(emptyList(), GlucoseLiteralScanner.findBannedLiterals(source))
    }

    @Test
    fun stillFlagsABannedFormThatSitsNextToAStringLiteral() {
        val source = """
            package com.ddiary.ui.sample
            val label = "threshold"
            val max = 500.0
        """.trimIndent()

        assertEquals(listOf("500.0"), GlucoseLiteralScanner.findBannedLiterals(source))
    }

    @Test
    fun uiCoreMainSourcesContainNoGlucoseMeaningDecimals() {
        val scope = Konsist.scopeFromProduction(moduleName = "ui-core")
        assertTrue(scope.files.isNotEmpty(), "Expected non-empty main Kotlin scope for module 'ui-core'")

        val violations = scope.files.flatMap { file ->
            GlucoseLiteralScanner.findBannedLiterals(file.text).map { literal ->
                "${file.path}: banned glucose literal '$literal' (read it from :core:domain)"
            }
        }

        assertEquals(
            emptyList(),
            violations,
            "ui-core must not hardcode glucose-meaning decimals:\n${violations.joinToString("\n")}",
        )
    }
}

internal object GlucoseLiteralScanner {
    private val COMMENTS_AND_STRINGS = Regex(
        """/\*[\s\S]*?\*/|//[^\r\n]*|\x22{3}[\s\S]*?\x22{3}|\x22(?:\\.|[^\x22\\])*\x22""",
    )
    private val BANNED_LITERALS = listOf("18.0182", "30.0", "500.0", "1.7", "27.7", "27.75")

    fun findBannedLiterals(source: String): List<String> {
        val stripped = COMMENTS_AND_STRINGS.replace(source, " ")
        return BANNED_LITERALS.filter { literal ->
            Regex("""(?<![\d.])""" + Regex.escape(literal) + """(?!\d)""").containsMatchIn(stripped)
        }
    }
}
