package com.ddiary.domain.meal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MealCodesTest {

    @Test
    fun textureCodesRoundTripAndUnknownCodesReturnNull() {
        assertEquals(listOf("liquid", "soft", "solid"), MealTexture.entries.map { it.code })
        MealTexture.entries.forEach { texture ->
            assertEquals(texture, MealTexture.fromCode(texture.code))
        }
        assertEquals(MealTexture.SOFT, MealTexture.fromCode(" SOFT "))
        assertNull(MealTexture.fromCode("crispy"))
        assertNull(MealTexture.fromCode(""))
    }

    @Test
    fun macroSourceCodesRoundTripAndUnknownCodesReturnNull() {
        assertEquals(
            listOf("manual", "history", "library", "barcode", "llm", "label"),
            MacroSource.entries.map { it.code },
        )
        MacroSource.entries.forEach { source ->
            assertEquals(source, MacroSource.fromCode(source.code))
        }
        assertEquals(MacroSource.LIBRARY, MacroSource.fromCode(" Library "))
        assertNull(MacroSource.fromCode("other"))
        assertNull(MacroSource.fromCode(""))
    }

    @Test
    fun durationMinutesRoundTripAndUnknownMinutesReturnNull() {
        assertEquals(
            listOf(0, 15, 30, 45),
            MealDuration.entries.map { it.minutes },
        )
        MealDuration.entries.forEach { duration ->
            assertEquals(duration, MealDuration.fromMinutes(duration.minutes))
        }
        assertNull(MealDuration.fromMinutes(10))
        assertNull(MealDuration.fromMinutes(-1))
    }
}
