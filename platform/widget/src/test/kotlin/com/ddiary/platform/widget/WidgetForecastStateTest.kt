package com.ddiary.platform.widget

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class WidgetForecastStateTest {
    private val forecast = WidgetForecast(
        points = listOf(
            WidgetForecastPoint(NOW + 5 * MINUTE, 130.0, 120.0, 140.0),
            WidgetForecastPoint(NOW + 10 * MINUTE, 135.0, 120.0, 150.0),
        ),
        caption = "Forecast · a picture, not advice",
        shortCaption = "Forecast, not advice",
    )

    private fun content(ageMin: Long, extension: WidgetExtension) = assertIs<WidgetState.Content>(
        buildWidgetState(reading(ageMin), listOf(reading(ageMin)), NOW, display(), extension),
    )

    @Test
    fun aFreshReadingDrawsTheForecastWithTheCaptionAsFooter() {
        val state = content(3, WidgetExtension(forecast = forecast))

        assertEquals(forecast, state.drawnForecast())
        assertEquals("Forecast · a picture, not advice", state.footerCaption(narrow = false))
        assertEquals("Forecast, not advice", state.footerCaption(narrow = true))
    }

    @Test
    fun staleAndNoDataReadingsDrawNoForecastAndKeepTheirFooter() {
        for (age in listOf(22L, 180L)) {
            val state = content(age, WidgetExtension(forecast = forecast))

            assertNull(state.drawnForecast())
            assertNull(state.footerCaption(narrow = false))
        }
    }

    @Test
    fun noForecastOrNoPointsKeepsTheSourceFooter() {
        assertNull(content(3, WidgetExtension.EMPTY).footerCaption(narrow = false))
        assertNull(content(3, WidgetExtension(forecast = forecast.copy(points = emptyList()))).drawnForecast())
    }

    @Test
    fun theSpokenLabelSaysTheCaptionAndTheInsulinLineWhenShown() {
        val shown = content(3, WidgetExtension(forecast = forecast, extraText = "IOB 1.2 · 4 U · 35 min"))
        val stale = content(22, WidgetExtension(forecast = forecast, extraText = "IOB 1.2"))

        assertEquals(
            "header, Forecast · a picture, not advice, IOB 1.2 · 4 U · 35 min",
            shown.spokenDescription("header"),
        )
        assertEquals("header, IOB 1.2", stale.spokenDescription("header"))
    }

    @Test
    fun withoutExtensionTextTheSpokenLabelIsUnchanged() {
        assertEquals("header", content(3, WidgetExtension.EMPTY).spokenDescription("header"))
    }
}
