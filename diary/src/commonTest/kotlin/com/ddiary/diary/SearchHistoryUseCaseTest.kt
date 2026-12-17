package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SearchHistoryUseCaseTest {
    private val glucose = FakeGlucoseRepository()
    private val insulin = FakeInsulinRepository()
    private val meals = FakeMealRepository()
    private val useCase = SearchHistoryUseCase(glucose, insulin, meals)

    @Test
    fun matchesLocalizedTypeWordsInsulinNamesAndSiteLabelsCaseInsensitively() = runTest {
        glucose.emit(listOf(reading("finger", NOW - 2 * HOUR_MS)))
        insulin.emitDoses(
            listOf(
                dose("bolus", NOW - HOUR_MS, insulinId = "fiasp", site = InjectionSite.ABDOMEN),
                dose(
                    "basal",
                    NOW - 3 * HOUR_MS,
                    insulinId = "lantus",
                    category = InsulinCategory.BASAL,
                    site = InjectionSite.ARM,
                ),
            ),
        )

        assertEquals(listOf("finger"), useCase.search("FINGER", english).first().recordIds())
        assertEquals(listOf("bolus", "basal"), useCase.search("insulin", english).first().recordIds())
        assertEquals(listOf("bolus"), useCase.search("fia", english).first().recordIds())
        assertEquals(listOf("basal"), useCase.search("БАЗАЛ", russian).first().recordIds())
        assertEquals(listOf("bolus"), useCase.search("живот", russian).first().recordIds())
        assertTrue(useCase.search("   ", english).first().recordIds().isEmpty())
        assertTrue(useCase.search("paste", english).first().recordIds().isEmpty())
    }

    @Test
    fun excludesImplausibleAndSoftDeletedRowsAndKeepsAirShots() = runTest {
        glucose.emit(
            listOf(
                reading("ok", NOW - HOUR_MS),
                reading("implausible", NOW - 2 * HOUR_MS, status = GlucosePlausibilityStatus.IMPLAUSIBLE),
                reading("deleted", NOW - 3 * HOUR_MS).also { glucose.deletedIds += it.id },
                reading("cgm", NOW - 4 * HOUR_MS, source = SourceId.CGM_DIRECT),
            ),
        )
        insulin.emitDoses(
            listOf(
                dose("air-shot", NOW - HOUR_MS).copy(isAirShot = true),
                dose("deleted-dose", NOW - 2 * HOUR_MS).also { insulin.deletedIds += it.id },
            ),
        )

        assertEquals(listOf("ok"), useCase.search("glucose", english).first().recordIds())
        assertEquals(listOf("air-shot"), useCase.search("insulin", english).first().recordIds())
    }

    @Test
    fun ordersNewestFirstGroupsByLocalDayAndHasNoMorePages() = runTest {
        val utcMidnight = UTC_MIDNIGHT_MS
        glucose.emit(
            listOf(
                reading("older", utcMidnight - 30 * MINUTE_MS, offsetSeconds = 7_200),
                reading("tie-a", utcMidnight + 30 * MINUTE_MS, offsetSeconds = -7_200),
                reading("tie-b", utcMidnight + 30 * MINUTE_MS, offsetSeconds = -7_200),
            ),
        )

        val feed = useCase.search("glucose", english).first()

        assertEquals(listOf("older", "tie-b", "tie-a"), feed.recordIds())
        assertEquals(listOf(20_000L, 19_999L), feed.days.map { it.localEpochDay })
        assertFalse(feed.hasMore)
    }

    @Test
    fun matchesMealTextComponentsAndMealWordBeyondSevenDaysAndHidesDeletedMeals() = runTest {
        meals.emitMeals(
            listOf(
                meal(
                    id = "borscht",
                    text = "Борщ с пастой",
                    components = listOf(component("Свёкла")),
                    utcEpochMs = NOW - 30 * DAY_MS,
                ),
                meal(
                    id = "imported",
                    text = "Imported snack",
                    components = emptyList(),
                    utcEpochMs = NOW - HOUR_MS,
                    source = SourceId.LOCAL_COMPANION,
                ),
                meal(
                    id = "deleted",
                    text = "Борщ удалённый",
                    components = listOf(component("Лук")),
                    utcEpochMs = NOW - 2 * HOUR_MS,
                ),
            ),
        )
        meals.markDeletedByUser("deleted")

        assertEquals(listOf("borscht"), useCase.search("борщ", russian).first().recordIds())
        assertEquals(listOf("borscht"), useCase.search("БОРЩ", russian).first().recordIds())
        assertEquals(listOf("borscht"), useCase.search("свёкла", russian).first().recordIds())
        assertEquals(listOf("borscht"), useCase.search("СВЁКЛА", russian).first().recordIds())
        assertEquals(listOf("imported", "borscht"), useCase.search("meal", english).first().recordIds())
        assertEquals(listOf("imported", "borscht"), useCase.search("ЕДА", russian).first().recordIds())
        assertTrue(useCase.search("удалённый", russian).first().recordIds().isEmpty())
        assertTrue(useCase.search("лук", russian).first().recordIds().isEmpty())
        assertTrue(meals.matchingQueries.contains(""))
        assertTrue(meals.matchingQueries.contains("борщ"))
    }

    private fun meal(
        id: String,
        text: String,
        components: List<MealComponent>,
        utcEpochMs: Long,
        source: SourceId = SourceId.MANUAL,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(text = text, components = components, source = source),
        eventTime = EventTime(utcEpochMs, 0),
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun component(name: String): MealComponent = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.G,
        unitCount = 100.0,
        macrosPerUnit = Macronutrients(carbsGrams = 0.08, proteinGrams = 0.01, fatGrams = 0.002),
        macroSource = MacroSource.MANUAL,
    )

    private fun reading(
        id: String,
        utcEpochMs: Long,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        source: SourceId = SourceId.MANUAL,
        offsetSeconds: Int = 0,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(124.0),
        status = status,
        eventTime = EventTime(utcEpochMs, offsetSeconds),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun dose(
        id: String,
        utcEpochMs: Long,
        insulinId: String = "fiasp",
        category: InsulinCategory = InsulinCategory.BOLUS,
        site: InjectionSite? = null,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = insulinId,
        category = category,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcEpochMs, 0),
        injectionSite = site,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private val russian = HistorySearchTerms(
        bolus = "болюс",
        basal = "базал",
        insulin = "инсулин",
        glucose = "глюкоза",
        fingerstick = "глюкометр",
        meal = "еда",
        siteLabels = mapOf(
            InjectionSite.ABDOMEN to "Живот",
            InjectionSite.ARM to "Плечо",
            InjectionSite.THIGH to "Бедро",
        ),
    )

    private val english = HistorySearchTerms(
        bolus = "bolus",
        basal = "basal",
        insulin = "insulin",
        glucose = "glucose",
        fingerstick = "fingerstick",
        meal = "meal",
        siteLabels = mapOf(
            InjectionSite.ABDOMEN to "Abdomen",
            InjectionSite.ARM to "Arm",
            InjectionSite.THIGH to "Thigh",
        ),
    )

    private companion object {
        const val MINUTE_MS = 60 * 1_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
        const val UTC_MIDNIGHT_MS = 20_000 * DAY_MS
        const val NOW = UTC_MIDNIGHT_MS + 12 * HOUR_MS
    }
}
