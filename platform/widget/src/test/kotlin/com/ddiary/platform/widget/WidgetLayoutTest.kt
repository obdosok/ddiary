package com.ddiary.platform.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WidgetLayoutTest {
    private fun layout(width: Int, height: Int, extra: Int = 0) = widgetLayout(DpSize(width.dp, height.dp), extra)

    @Test
    fun taller_widget_gets_taller_chart() {
        assertTrue(layout(250, 180).chartHeightDp > layout(250, 110).chartHeightDp)
    }

    @Test
    fun default_four_by_two_has_a_chart_taller_than_the_old_fixed_band() {
        assertTrue(layout(250, 110).chartHeightDp > 0)
        assertFalse(layout(250, 110).compact)
    }

    @Test
    fun width_170_has_two_lines_and_smaller_value_text() {
        val narrow = layout(170, 110)
        assertTrue(narrow.twoLineValue)
        assertTrue(narrow.valueSizeSp < layout(250, 110).valueSizeSp)
        assertFalse(layout(180, 110).twoLineValue)
    }

    @Test
    fun two_by_two_keeps_all_elements() {
        val layout = layout(110, 110)
        assertFalse(layout.compact)
        assertTrue(layout.twoLineValue)
        assertTrue(layout.chartHeightDp > 0)
    }

    @Test
    fun two_by_one_is_value_only() {
        assertTrue(layout(110, 40).compact)
    }

    @Test
    fun extra_footer_line_takes_height_from_the_chart() {
        assertEquals(layout(250, 180).chartHeightDp - 15, layout(250, 180, extra = 1).chartHeightDp)
    }
}
