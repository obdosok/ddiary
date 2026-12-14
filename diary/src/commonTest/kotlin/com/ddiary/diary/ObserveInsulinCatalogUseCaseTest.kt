package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveInsulinCatalogUseCaseTest {
    @Test
    fun forwardsEntriesWithCategoryTimingsAndBuiltInFlagUnchanged() = runTest {
        val fiasp = InsulinCatalogEntry(
            id = "fiasp",
            name = "Fiasp",
            category = InsulinCategory.BOLUS,
            onset = "~5 min",
            peak = "30–90 min",
            totalDuration = "3–5 h",
            isBuiltIn = true,
        )
        val lantus = InsulinCatalogEntry(
            id = "lantus",
            name = "Lantus",
            category = InsulinCategory.BASAL,
            onset = null,
            peak = null,
            totalDuration = null,
            isBuiltIn = true,
        )
        val useCase = ObserveInsulinCatalogUseCase(FixedInsulinCatalogRepository(listOf(fiasp, lantus)))

        assertEquals(listOf(fiasp, lantus), useCase().first())
    }

    @Test
    fun preservesCatalogOrderFromTheRepository() = runTest {
        val humalog = entry(id = "humalog", order = 1)
        val apidra = entry(id = "apidra", order = 2)
        val useCase = ObserveInsulinCatalogUseCase(FixedInsulinCatalogRepository(listOf(humalog, apidra)))

        assertEquals(listOf("humalog", "apidra"), useCase().first().map { it.id })
    }

    private fun entry(id: String, order: Int): InsulinCatalogEntry = InsulinCatalogEntry(
        id = id,
        name = "Name $order",
        category = InsulinCategory.BOLUS,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = true,
    )
}
