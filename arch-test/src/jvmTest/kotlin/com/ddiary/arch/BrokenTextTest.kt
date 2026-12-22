package com.ddiary.arch

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** UTF-8 text read as a one-byte code page shows up as broken characters on screen (T10.87). */
class BrokenTextTest {
    private val brokenText = Regex("[ÂÃ][\u0080-¿]|â€|�")

    @Test
    fun detectsAMiddleDotAndADashReadInTheWrongCodePage() {
        assertTrue(brokenText.containsMatchIn("20:59 Â· 4 U"))
        assertTrue(brokenText.containsMatchIn("30â€“500"))
    }

    @Test
    fun mainKotlinSourcesContainNoBrokenText() {
        val files = Konsist.scopeFromProduction().files
        assertTrue(files.isNotEmpty())

        assertEquals(emptyList(), files.filter { brokenText.containsMatchIn(it.text) }.map { it.path })
    }
}
