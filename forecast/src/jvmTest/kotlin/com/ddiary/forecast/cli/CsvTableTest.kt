package com.ddiary.forecast.cli

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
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

    @Test
    fun anOldFormatMealsFileHasNoComponents() {
        val meals = DiaryCsv.meals("m.csv", "timeMs,carbsGrams,fatGrams,proteinGrams\n1000,40,5,")
        assertEquals(MealRow(1000, 40.0, 5.0, null), meals.single())
        assertTrue(meals.single().components.isEmpty())
    }

    @Test
    fun theComponentsColumnGivesTextureSugarsShareAndMacrosPerComponent() {
        val text = "timeMs,carbsGrams,fatGrams,proteinGrams,components\n" +
            "1000,26,25,10,liquid|0.05|20||;solid||6|25|10\n" +
            "2000,40,,,\n" +
            "3000,30,,,||30||"
        val meals = DiaryCsv.meals("m.csv", text)
        val (beer, nuts) = meals[0].components
        assertEquals(MealTexture.LIQUID, beer.texture)
        assertEquals(0.05, beer.sugarsShare)
        fun macros(c: MealComponent) = c.totalMacros.let { listOf(it.carbsGrams, it.fatGrams, it.proteinGrams) }
        assertEquals(listOf(20.0, 0.0, 0.0), macros(beer))
        assertEquals(MealTexture.SOLID, nuts.texture)
        assertNull(nuts.sugarsShare)
        assertEquals(listOf(6.0, 25.0, 10.0), macros(nuts))
        assertTrue(meals[1].components.isEmpty())
        val unknown = meals[2].components.single()
        assertNull(unknown.texture)
        assertNull(unknown.sugarsShare)
        assertEquals(30.0, unknown.totalMacros.carbsGrams)
    }

    @Test
    fun aBadComponentFailsWithTheLineNumberAndNoValue() {
        val bad = listOf(
            "gooey|0.5|20||", "soft|1.5|20||", "soft|0.5|-20||", "soft|0.5|||", "soft|0.5|20|1", "soft|x|20||",
        )
        for (cell in bad) {
            val e = assertFailsWith<CsvFormatException> {
                DiaryCsv.meals("m.csv", "timeMs,carbsGrams,fatGrams,proteinGrams,components\n1000,20,,,$cell")
            }
            assertTrue(e.message.orEmpty().startsWith("m.csv line 2: component 1"), e.message)
            assertTrue("gooey" !in e.message.orEmpty() && "1.5" !in e.message.orEmpty(), e.message)
        }
    }
}
