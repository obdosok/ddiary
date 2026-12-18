package com.ddiary.ui.screen.composer

import kotlin.test.Test
import kotlin.test.assertEquals

class MealChipTruncationTest {
    @Test
    fun aNameOfAtMostTheLimitIsKeptWhole() {
        assertEquals("", truncateGraphemes("", 22))
        assertEquals("Oats", truncateGraphemes("Oats", 22))
        val exact = "a".repeat(22)
        assertEquals(exact, truncateGraphemes(exact, 22))
    }

    @Test
    fun aLongerNameKeepsTheLimitAndAnEllipsis() {
        assertEquals("a".repeat(22) + "…", truncateGraphemes("a".repeat(23), 22))
    }

    @Test
    fun aUserPerceivedCharacterIsNeverSplit() {
        // A family emoji is one grapheme made of several code points joined by zero-width joiners.
        val family = "👨‍👩‍👧"
        assertEquals(family + "b…", truncateGraphemes(family + "bc", 2))
    }
}
