package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class ResolveDefaultInsulinUseCaseTest {
    @Test
    fun usesTheMostRecentlyUsedInsulinOfThatType() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = "humalog"
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(catalog()), repository)

        assertEquals("humalog", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun asksTheRepositoryForTheRequestedTypeOnly() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BASAL] = "tresiba"
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(catalog()), repository)

        assertEquals("tresiba", useCase(InsulinCategory.BASAL))
        assertEquals(listOf(InsulinCategory.BASAL), repository.latestRequests)
    }

    @Test
    fun fallsBackToTheFirstBuiltInOfThatTypeInCatalogOrder() = runTest {
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(catalog()), FakeInsulinRepository())

        assertEquals("fiasp", useCase(InsulinCategory.BOLUS))
        assertEquals("lantus", useCase(InsulinCategory.BASAL))
    }

    @Test
    fun keepsTheCatalogOrderInsteadOfTheIdOrder() = runTest {
        val entries = listOf(
            entry("novorapid", InsulinCategory.BOLUS, order = 1),
            entry("fiasp", InsulinCategory.BOLUS, order = 2),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), FakeInsulinRepository())

        assertEquals("novorapid", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun prefersTheFirstBuiltInOverACustomInsulinThatComesFirst() = runTest {
        val entries = listOf(
            entry("my-bolus", InsulinCategory.BOLUS, order = 11, isBuiltIn = false),
            entry("fiasp", InsulinCategory.BOLUS, order = 1),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), FakeInsulinRepository())

        assertEquals("fiasp", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun usesTheFirstInsulinOfThatTypeWhenNoEntryIsBuiltIn() = runTest {
        val entries = listOf(
            entry("my-bolus", InsulinCategory.BOLUS, order = 11, isBuiltIn = false),
            entry("my-other", InsulinCategory.BOLUS, order = 12, isBuiltIn = false),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), FakeInsulinRepository())

        assertEquals("my-bolus", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun ignoresARecentlyUsedInsulinThatLeftTheCatalog() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = "discontinued"
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(catalog()), repository)

        assertEquals("fiasp", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun ignoresARecentIdOfTheOtherType() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = "lantus"
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(catalog()), repository)

        assertEquals("fiasp", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun skipsAHiddenMostRecentlyUsedInsulin() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = "custom-hidden"
        val entries = listOf(
            entry("fiasp", InsulinCategory.BOLUS, order = 1),
            entry("custom-hidden", InsulinCategory.BOLUS, order = 11, isBuiltIn = false, isHidden = true),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), repository)

        assertEquals("fiasp", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun skipsAHiddenBuiltInWhenFallingBackToTheFirstBuiltIn() = runTest {
        val entries = listOf(
            entry("fiasp", InsulinCategory.BOLUS, order = 1, isHidden = true),
            entry("humalog", InsulinCategory.BOLUS, order = 2),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), FakeInsulinRepository())

        assertEquals("humalog", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun skipsHiddenEntriesWhenFallingBackToTheFirstEntryOfThatType() = runTest {
        val entries = listOf(
            entry("custom-hidden", InsulinCategory.BOLUS, order = 1, isBuiltIn = false, isHidden = true),
            entry("custom-visible", InsulinCategory.BOLUS, order = 2, isBuiltIn = false),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), FakeInsulinRepository())

        assertEquals("custom-visible", useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun returnsNullWhenEveryInsulinOfThatTypeIsHidden() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BOLUS] = "fiasp"
        val entries = listOf(
            entry("fiasp", InsulinCategory.BOLUS, order = 1, isHidden = true),
            entry("humalog", InsulinCategory.BOLUS, order = 2, isHidden = true),
        )
        val useCase = ResolveDefaultInsulinUseCase(FixedInsulinCatalogRepository(entries), repository)

        assertNull(useCase(InsulinCategory.BOLUS))
    }

    @Test
    fun returnsNullWhenTheCatalogHasNoInsulinOfThatType() = runTest {
        val repository = FakeInsulinRepository()
        repository.latestByCategory[InsulinCategory.BASAL] = "lantus"
        val useCase = ResolveDefaultInsulinUseCase(
            FixedInsulinCatalogRepository(catalog().filter { it.category == InsulinCategory.BOLUS }),
            repository,
        )

        assertNull(useCase(InsulinCategory.BASAL))
    }

    private fun catalog(): List<InsulinCatalogEntry> = listOf(
        entry("fiasp", InsulinCategory.BOLUS, order = 1),
        entry("humalog", InsulinCategory.BOLUS, order = 2),
        entry("lantus", InsulinCategory.BASAL, order = 3),
        entry("tresiba", InsulinCategory.BASAL, order = 4),
    )

    private fun entry(
        id: String,
        category: InsulinCategory,
        order: Int,
        isBuiltIn: Boolean = true,
        isHidden: Boolean = false,
    ): InsulinCatalogEntry = InsulinCatalogEntry(
        id = id,
        name = "Name $order",
        category = category,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = isBuiltIn,
        isHidden = isHidden,
    )
}
