package com.ddiary.diary

import kotlin.test.Test
import kotlin.test.assertFailsWith

class FavouriteTest {
    @Test
    fun requiresANonBlankName() {
        assertFailsWith<IllegalArgumentException> { favourite(name = "") }
        assertFailsWith<IllegalArgumentException> { favourite(name = "   ") }
    }

    private fun favourite(name: String): Favourite = Favourite(
        kind = FavouriteKind.MEAL,
        name = name,
        components = emptyList(),
        pinnedAtMs = 1_000,
    )
}
