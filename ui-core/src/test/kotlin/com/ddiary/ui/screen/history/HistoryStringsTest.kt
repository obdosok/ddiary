package com.ddiary.ui.screen.history

import com.ddiary.ui.R
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HistoryStringsTest {
    @Test
    fun subtitleSeparatorResourceKeepsTheSurroundingSpaces() {
        assertEquals(
            " · ",
            RuntimeEnvironment.getApplication().getString(R.string.history_row_subtitle_separator),
        )
    }

    @Test
    fun englishHistorySearchWordForMeals() {
        assertEquals(
            "meal",
            RuntimeEnvironment.getApplication().getString(R.string.history_search_type_meal),
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun russianHistorySearchWordForMeals() {
        assertEquals(
            "еда",
            RuntimeEnvironment.getApplication().getString(R.string.history_search_type_meal),
        )
    }
}
