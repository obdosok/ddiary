package com.ddiary.domain.insulin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InsulinCatalogEntryTest {
    @Test
    fun keepsStatedTimingsVerbatimIncludingApproximationAndRanges() {
        val entry = entry(onset = "~5 min", peak = "30–90 min", totalDuration = "3–5 h")

        assertEquals("~5 min", entry.onset)
        assertEquals("30–90 min", entry.peak)
        assertEquals("3–5 h", entry.totalDuration)
    }

    @Test
    fun allowsNullTimingsWhenTheSpecStatesNoValue() {
        val entry = entry(onset = null, peak = null, totalDuration = null)

        assertNull(entry.onset)
        assertNull(entry.peak)
        assertNull(entry.totalDuration)
    }

    @Test
    fun rejectsBlankIdOrName() {
        assertFailsWith<IllegalArgumentException> { entry(id = " ") }
        assertFailsWith<IllegalArgumentException> { entry(name = "") }
    }

    @Test
    fun isVisibleByDefaultAndCarriesTheHiddenFlagWhenSet() {
        assertFalse(entry().isHidden)
        assertTrue(entry().copy(isHidden = true).isHidden)
    }

    private fun entry(
        id: String = "fiasp",
        name: String = "Fiasp",
        onset: String? = "~5 min",
        peak: String? = "30–90 min",
        totalDuration: String? = "3–5 h",
    ): InsulinCatalogEntry = InsulinCatalogEntry(
        id = id,
        name = name,
        category = InsulinCategory.BOLUS,
        onset = onset,
        peak = peak,
        totalDuration = totalDuration,
        isBuiltIn = true,
    )
}
