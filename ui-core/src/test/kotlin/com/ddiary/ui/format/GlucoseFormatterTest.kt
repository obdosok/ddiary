package com.ddiary.ui.format

import com.ddiary.domain.EventTime
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class GlucoseFormatterTest {
    private val labels = UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")
    private val formatter = GlucoseFormatter(Locale.ENGLISH, labels)
    private val russianFormatter = GlucoseFormatter(Locale.forLanguageTag("ru"), labels)

    @Test
    fun formatsMgDlAsTheNearestWholeNumberWithHalfToEvenTies() {
        assertEquals("124\u00A0mg/dL", formatter.format(GlucoseValue.fromMgDl(123.5), DisplayUnit.MG_DL))
        assertEquals("124\u00A0mg/dL", formatter.format(GlucoseValue.fromMgDl(124.5), DisplayUnit.MG_DL))
        assertEquals("126\u00A0mg/dL", formatter.format(GlucoseValue.fromMgDl(125.5), DisplayUnit.MG_DL))
        assertEquals("500\u00A0mg/dL", formatter.format(GlucoseValue.fromMgDl(500.0), DisplayUnit.MG_DL))
    }

    @Test
    fun formatsMgDlWithoutGroupingSeparators() {
        assertEquals("1234\u00A0mg/dL", formatter.format(GlucoseValue.fromMgDl(1234.0), DisplayUnit.MG_DL))
    }

    @Test
    fun formatsMmolLWithExactlyOneDecimalAndNoReRounding() {
        assertEquals("6.9\u00A0mmol/L", formatter.format(GlucoseValue.fromMmolL(6.9), DisplayUnit.MMOL_L))
        assertEquals("27.7\u00A0mmol/L", formatter.format(GlucoseValue.fromMgDl(500.0), DisplayUnit.MMOL_L))
    }

    @Test
    fun usesTheLocaleDecimalSeparator() {
        val russianFormatter = GlucoseFormatter(Locale.forLanguageTag("ru"), labels)

        assertEquals("6,9\u00A0mmol/L", russianFormatter.format(GlucoseValue.fromMmolL(6.9), DisplayUnit.MMOL_L))
        assertEquals("6.9\u00A0mmol/L", formatter.format(GlucoseValue.fromMmolL(6.9), DisplayUnit.MMOL_L))
    }

    @Test
    fun exposesValueAndUnitSeparatelyForHeadersThatStyleThemDifferently() {
        assertEquals("124", formatter.formatValue(GlucoseValue.fromMgDl(124.4), DisplayUnit.MG_DL))
        assertEquals("mg/dL", formatter.formatUnit(DisplayUnit.MG_DL))
        assertEquals("6,9", russianFormatter.formatValue(GlucoseValue.fromMmolL(6.9), DisplayUnit.MMOL_L))
        assertEquals("mmol/L", russianFormatter.formatUnit(DisplayUnit.MMOL_L))
    }

    @Test
    fun formatsTheRangeByJoiningTheBoundsWithAnEnDash() {
        assertEquals("30\u2013500\u00A0mg/dL", formatter.formatRange(30.0, 500.0, DisplayUnit.MG_DL))
        assertEquals("1.7\u201327.7\u00A0mmol/L", formatter.formatRange(30.0, 500.0, DisplayUnit.MMOL_L))
        assertEquals("30\u2013500", formatter.formatRange(30.0, 500.0, DisplayUnit.MG_DL, includeUnit = false))
        assertEquals("1.7\u201327.7", formatter.formatRange(30.0, 500.0, DisplayUnit.MMOL_L, includeUnit = false))
    }

    @Test
    fun formatsSignedDeltasInBothUnitsUsingTheDisplayRounding() {
        assertEquals("+5", formatter.formatDelta(5.4, DisplayUnit.MG_DL))
        assertEquals("\u221212", formatter.formatDelta(-12.4, DisplayUnit.MG_DL))
        assertEquals("+0.2", formatter.formatDelta(3.6, DisplayUnit.MMOL_L))
        assertEquals("\u22120.3", formatter.formatDelta(-5.4, DisplayUnit.MMOL_L))
    }

    @Test
    fun formatsDeltasThatRoundToZeroWithoutASign() {
        assertEquals("0", formatter.formatDelta(0.4, DisplayUnit.MG_DL))
        assertEquals("0", formatter.formatDelta(-0.4, DisplayUnit.MG_DL))
        assertEquals("0.0", formatter.formatDelta(0.5, DisplayUnit.MMOL_L))
        assertEquals("0.0", formatter.formatDelta(-0.5, DisplayUnit.MMOL_L))
        assertEquals("0.0", formatter.formatDelta(0.0, DisplayUnit.MMOL_L))
    }

    @Test
    fun formatsRussianDeltasWithADecimalComma() {
        assertEquals("+0,2", russianFormatter.formatDelta(3.6, DisplayUnit.MMOL_L))
        assertEquals("\u22120,3", russianFormatter.formatDelta(-5.4, DisplayUnit.MMOL_L))
    }

    @Test
    fun parsesMgDlTextThroughTheDomainValueTypeIncludingADecimalComma() {
        val expected = GlucoseValue.fromMgDl(124.5)

        assertEquals(GlucoseInputParseResult.Valid(expected), formatter.parse("124.5", DisplayUnit.MG_DL))
        assertEquals(GlucoseInputParseResult.Valid(expected), formatter.parse(" 124,5 ", DisplayUnit.MG_DL))
        assertEquals(GlucoseInputParseResult.Valid(expected), formatter.parse("+124.5", DisplayUnit.MG_DL))
    }

    @Test
    fun reportsBlankInputAsEmpty() {
        assertEquals(GlucoseInputParseResult.Empty, formatter.parse("", DisplayUnit.MG_DL))
        assertEquals(GlucoseInputParseResult.Empty, formatter.parse("   \t", DisplayUnit.MG_DL))
    }

    @Test
    fun rejectsUnparseableTextAsNotANumber() {
        val rejected = listOf(
            "abc",
            "12a",
            "1e3",
            "1.2.3",
            "1,2,3",
            "1 2",
            ".",
            "+",
            "1.",
            "NaN",
            "Infinity",
        )

        for (text in rejected) {
            assertEquals(GlucoseInputParseResult.NotANumber, formatter.parse(text, DisplayUnit.MG_DL), "input '$text'")
        }
    }

    @Test
    fun rejectsZeroAndNegativeValuesAsNotPositive() {
        val rejected = listOf("0", "0.0", "0,0", "-5", "-0.1", "+0")

        for (text in rejected) {
            assertEquals(
                GlucoseInputParseResult.NotPositive,
                formatter.parse(text, DisplayUnit.MG_DL),
                "input '$text'",
            )
        }
    }

    @Test
    fun roundTripsAValidMmolLInput() {
        val parsed = formatter.parse("6.9", DisplayUnit.MMOL_L)

        assertEquals(GlucoseInputParseResult.Valid(GlucoseValue.fromMmolL(6.9)), parsed)
        assertEquals("6.9\u00A0mmol/L", formatter.format(GlucoseValue.fromMmolL(6.9), DisplayUnit.MMOL_L))
    }

    @Test
    fun reportsAFinitelyParsedValueThatOverflowsTheCanonicalUnitAsNotANumber() {
        val hugeFiniteInput = "1" + "0".repeat(307)

        assertEquals(GlucoseInputParseResult.NotANumber, formatter.parse(hugeFiniteInput, DisplayUnit.MMOL_L))
    }

    @Test
    fun parsesRawDisplayValuesForRangeValidationWithoutRounding() {
        assertEquals(124.5, formatter.parseDisplayValue(" 124,5 "))
        assertEquals(5.55, formatter.parseDisplayValue("5.55"))
        assertEquals(27.8, formatter.parseDisplayValue("27,8"))
        assertNull(formatter.parseDisplayValue(""))
        assertNull(formatter.parseDisplayValue("abc"))
        assertNull(formatter.parseDisplayValue("0"))
        assertNull(formatter.parseDisplayValue("-5"))
        // Values beyond the display bounds belong to validation; only an overflowing number is unparseable.
        assertEquals(1.0e307, formatter.parseDisplayValue("1" + "0".repeat(307)))
        assertNull(formatter.parseDisplayValue("1" + "0".repeat(400)))
    }

    @Test
    fun formatsTheLocalTimeFromTheStoredOffsetAcrossPositiveAndNegativeOffsets() {
        val locale = Locale.UK
        val localeFormatter = GlucoseFormatter(locale, labels)
        val utcNoon = LocalDateTime.of(2026, 12, 13, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val parsingFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(locale)

        val positive = localeFormatter.formatEventTime(EventTime(utcNoon, 2 * 3_600))
        val negative = localeFormatter.formatEventTime(EventTime(utcNoon, -5 * 3_600))

        assertEquals(LocalDateTime.of(2026, 12, 13, 14, 0), parsingFormatter.parse(positive, LocalDateTime::from))
        assertEquals(LocalDateTime.of(2026, 12, 13, 7, 0), parsingFormatter.parse(negative, LocalDateTime::from))
        assertNotEquals(positive, negative)
    }
}
