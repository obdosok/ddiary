package com.ddiary.forecast.cli

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CsvTableTest {
    @Test
    fun parsesReadingsAndIgnoresBlankLines() {
        val text = "timeMs,mgDl\n\n2000,120.5\r\n\n1000,99\n"
        val readings = DiaryCsv.readings("r.csv", text)
        assertEquals(listOf(1000L, 2000L), readings.map { it.timeMs })
        assertEquals(listOf(99.0, 120.5), readings.map { it.mgDl })
    }

    @Test
    fun emptyFatAndProteinAreUnknown() {
        val meals = DiaryCsv.meals("m.csv", "timeMs,carbsGrams,fatGrams,proteinGrams\n1000,40,,\n2000,30,5,8")
        assertNull(meals[0].fatGrams)
        assertNull(meals[0].proteinGrams)
        assertEquals(5.0, meals[1].fatGrams)
        assertEquals(8.0, meals[1].proteinGrams)
    }

    @Test
    fun parsesInsulin() {
        val doses = DiaryCsv.insulin("i.csv", "timeMs,units,insulinId\n1000,2.5,fiasp")
        assertEquals("fiasp", doses.single().insulinId)
        assertEquals(2.5, doses.single().units)
    }

    @Test
    fun wrongHeaderFailsWithFileName() {
        val e = assertFailsWith<CsvFormatException> { DiaryCsv.readings("r.csv", "time,mgdl\n1000,99") }
        assertTrue("r.csv line 1" in e.message.orEmpty())
        assertFailsWith<CsvFormatException> { DiaryCsv.readings("r.csv", "") }
    }

    @Test
    fun malformedLineNamesFileAndLineButNoValue() {
        val bad = listOf("1000,abc", "9171,", "9171,-5", "9171,1,2", "x9171,100")
        for (row in bad) {
            val e = assertFailsWith<CsvFormatException> { DiaryCsv.readings("r.csv", "timeMs,mgDl\n\n1000,99\n$row") }
            val message = e.message.orEmpty()
            assertTrue(message.startsWith("r.csv line 4"), message)
            assertTrue("9171" !in message && "abc" !in message, message)
        }
    }

    @Test
    fun badMealAndDoseValuesFailWithLineNumber() {
        val meal = assertFailsWith<CsvFormatException> {
            DiaryCsv.meals("m.csv", "timeMs,carbsGrams,fatGrams,proteinGrams\n1000,40,-7777,")
        }
        assertEquals("m.csv line 2: a macro is negative", meal.message)
        val dose = assertFailsWith<CsvFormatException> {
            DiaryCsv.insulin("i.csv", "timeMs,units,insulinId\n1000,2,")
        }
        assertEquals("i.csv line 2: column 3 is empty", dose.message)
    }
}
