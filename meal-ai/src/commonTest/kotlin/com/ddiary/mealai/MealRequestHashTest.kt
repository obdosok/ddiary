package com.ddiary.mealai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class MealRequestHashTest {
    private class Parts {
        var mode = MealAnalysisMode.MEAL
        var text: String? = "two eggs"
        var refinement: MealRefinementFingerprint? = null
        var photos: List<ByteArray> = emptyList()
        var languageTag = "en"
        var host = "api.example.com"
        var model = "m1"
    }

    private fun hash(change: Parts.() -> Unit = {}): String {
        val parts = Parts().apply(change)
        return MealRequestHash.of(
            MealRequestFingerprint(
                parts.mode,
                parts.text,
                parts.refinement,
                parts.photos,
                parts.languageTag,
                parts.host,
                parts.model,
            ),
        )
    }

    @Test
    fun fnvMatchesPublishedVectors() {
        assertEquals(0xcbf29ce484222325uL, MealRequestHash.fnv1a64(ByteArray(0)))
        assertEquals(0xaf63dc4c8601ec8cuL, MealRequestHash.fnv1a64("a".encodeToByteArray()))
        assertEquals(0x85944171f73967e8uL, MealRequestHash.fnv1a64("foobar".encodeToByteArray()))
    }

    @Test
    fun identicalInputsGiveTheSameSixteenLowercaseHexChars() {
        val value = hash { photos = listOf(byteArrayOf(1, 2, 3)) }

        assertEquals(value, hash { photos = listOf(byteArrayOf(1, 2, 3)) })
        assertTrue(Regex("[0-9a-f]{16}").matches(value), value)
    }

    @Test
    fun everyInputChangesTheDigest() {
        val base = hash()
        val variants = listOf(
            hash { mode = MealAnalysisMode.LABEL },
            hash { text = "two egg" },
            hash { refinement = MealRefinementFingerprint("{}", "more sauce") },
            hash { photos = listOf(byteArrayOf(0)) },
            hash { languageTag = "ru" },
            hash { host = "other.example.com" },
            hash { model = "m2" },
        )

        variants.forEach { assertNotEquals(base, it) }
        assertEquals(variants.size, variants.toSet().size)
    }

    @Test
    fun sameInputInAnotherLanguageGivesAnotherHash() {
        assertNotEquals(hash { languageTag = "en" }, hash { languageTag = "ru" })
        assertEquals(hash { languageTag = "ru" }, hash { languageTag = "ru" })
    }

    @Test
    fun refinementsDifferingOnlyInClarificationGetDifferentHashes() {
        val draft = "[]"

        assertNotEquals(
            hash { refinement = MealRefinementFingerprint(draft, "more sauce") },
            hash { refinement = MealRefinementFingerprint(draft, "less sauce") },
        )
        assertEquals(
            hash { refinement = MealRefinementFingerprint(draft, "more sauce") },
            hash { refinement = MealRefinementFingerprint(draft, "more sauce") },
        )
    }

    @Test
    fun fieldBoundariesAndAbsenceAreDistinct() {
        assertNotEquals(
            hash { text = "ab"; refinement = MealRefinementFingerprint("c", "d") },
            hash { text = "a"; refinement = MealRefinementFingerprint("bc", "d") },
        )
        assertNotEquals(
            hash { refinement = MealRefinementFingerprint("ab", "c") },
            hash { refinement = MealRefinementFingerprint("a", "bc") },
        )
        assertNotEquals(hash { text = null }, hash { text = "" })
        assertNotEquals(hash { photos = emptyList() }, hash { photos = listOf(ByteArray(0)) })
    }

    @Test
    fun photoSetAndOrderChangeTheDigest() {
        val a = byteArrayOf(1)
        val b = byteArrayOf(2)

        assertNotEquals(hash { photos = listOf(a) }, hash { photos = listOf(a, b) })
        assertNotEquals(hash { photos = listOf(a, b) }, hash { photos = listOf(b, a) })
        assertNotEquals(hash { photos = listOf(byteArrayOf(1, 2)) }, hash { photos = listOf(a, b) })
        assertEquals(hash { photos = listOf(a, b) }, hash { photos = listOf(byteArrayOf(1), byteArrayOf(2)) })
    }
}
