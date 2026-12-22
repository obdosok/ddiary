package com.ddiary.ui.chart

import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChartDayLabelTest {
    private val range = "%1\$s – %2\$s"

    @Test
    fun aWindowInsideOneDayShowsThatDate() {
        val viewport = ChartViewport(utc(2026, 12, 20, 8, 0), utc(2026, 12, 20, 14, 0))

        assertEquals("Sun 20 December", chartDayLabel(viewport, { 0 }, Locale.UK, range, away = true))
    }

    @Test
    fun aWindowAcrossMidnightShowsBothDates() {
        val viewport = ChartViewport(utc(2026, 12, 19, 20, 0), utc(2026, 12, 20, 2, 0))

        assertEquals("Sat 19 December – Sun 20 December", chartDayLabel(viewport, { 0 }, Locale.UK, range, away = true))
    }

    @Test
    fun aWindowEndingExactlyAtMidnightShowsOnlyTheEarlierDay() {
        val viewport = ChartViewport(utc(2026, 12, 19, 18, 0), utc(2026, 12, 20, 0, 0))

        assertEquals("Sat 19 December", chartDayLabel(viewport, { 0 }, Locale.UK, range, away = true))
    }

    @Test
    fun theDatesFollowTheRecordOffset() {
        val viewport = ChartViewport(utc(2026, 12, 19, 22, 30), utc(2026, 12, 19, 23, 30))

        assertEquals("Sat 19 December", chartDayLabel(viewport, { 0 }, Locale.UK, range, away = true))
        assertEquals("Sun 20 December", chartDayLabel(viewport, { 7_200 }, Locale.UK, range, away = true))
    }

    @Test
    fun theLabelIsHiddenAtTheLiveEnd() {
        val viewport = ChartViewport(utc(2026, 12, 20, 8, 0), utc(2026, 12, 20, 14, 0))

        assertNull(chartDayLabel(viewport, { 0 }, Locale.UK, range, away = false))
    }

    @Test
    fun theLabelFollowsTheLocale() {
        val viewport = ChartViewport(utc(2026, 12, 20, 8, 0), utc(2026, 12, 20, 14, 0))

        assertEquals("вс 20 декабря", chartDayLabel(viewport, { 0 }, Locale.forLanguageTag("ru"), range, away = true))
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
}
