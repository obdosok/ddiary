package com.ddiary.ingest.localevents

import com.ddiary.domain.PullResult
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.CarbsSource
import com.ddiary.domain.meal.MealSourceEvent
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalEventsMappingTest {

    private fun sourceReturning(body: String): LocalEventsSource {
        val engine = MockEngine {
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
        }
        return LocalEventsSource(HttpClient(engine), RecordingOffsetResolver())
    }

    @Test
    fun mapsBolusBasalAndPrimeWithIntegerAndFloatUnits() = runTest {
        val events = listOf(
            insulinEvent("insulin:bolus", "5", "bolus", "Rapid-Acting X"),
            insulinEvent("insulin:basal", "4.5", "basal", "Long-Acting Y", revision = 2),
            insulinEvent("insulin:prime", "1.5", "prime", "Rapid-Acting X")
                .replace("\"delivered\"", "\"future-status-ignored\""),
        )
        val source = sourceReturning(pageJson(nextAfter = 3, events = events))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch
        val mapped = page.events.map { assertIs<InsulinSourceEvent.Active>(it) }

        assertEquals(0, page.skipped)
        assertEquals(listOf(InsulinUnits(5.0), InsulinUnits(4.5), InsulinUnits(1.5)), mapped.map { it.units })
        assertEquals(listOf(InsulinKind.BOLUS, InsulinKind.BASAL, InsulinKind.PRIME), mapped.map { it.kind })
        assertEquals(
            listOf("Rapid-Acting X", "Long-Acting Y", "Rapid-Acting X"),
            mapped.map { it.product },
        )
        assertEquals(listOf("insulin:bolus", "insulin:basal", "insulin:prime"), mapped.map { it.externalId })
        assertEquals(listOf(1L, 2L, 1L), mapped.map { it.sourceRevision })
        assertTrue(mapped.all { it.source == SourceId.LOCAL_COMPANION && !it.isDeleted })
    }

    @Test
    fun skipsEventsWithUnknownTypeOrInsulinKindWithoutFailingThePage() = runTest {
        val events = listOf(
            """{"seq":1,"id":"activity:1","revision":1,"type":"activity",""" +
                """"occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-24T22:34:01.000Z",""" +
                """"deleted":false,"steps":1200}""",
            insulinEvent("insulin:unknown", "2", "pump", "ignored"),
            insulinEvent("insulin:ok", "2", "bolus", "Rapid-Acting X"),
        )
        val source = sourceReturning(pageJson(nextAfter = 3, hasMore = true, events = events))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        assertEquals(LocalEventsCursor(after = 3, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals(2, page.skipped)
        val event = assertIs<InsulinSourceEvent.Active>(page.events.single())
        assertEquals("insulin:ok", event.externalId)
        assertEquals(InsulinUnits(2.0), event.units)
    }

    @Test
    fun ignoresUnknownFieldsAndMapsMealVerbatimWithCarbsAndAnalysis() = runTest {
        val analysis = "Beet soup\nNAME: Beet soup\nGI: 45"
        val meal = """{"seq":1055,"id":"meal:207","revision":1,"type":"meal",""" +
            """"occurred_at":"2026-07-25T20:33:21.293Z","received_at":"2026-07-29T13:05:33.012Z",""" +
            """"deleted":false,"text":"  beet soup  ","carbs_g":41,"carbs_source":"manual",""" +
            """"analysis":"Beet soup\nNAME: Beet soup\nGI: 45","carb_evidence":"ignored","future_field":{"a":1}}"""
        val response = """{"version":1,"source_id":"$TEST_SOURCE_ID","next_after":1055,"has_more":false,""" +
            """"future_root":true,"events":[$meal]}"""
        val source = sourceReturning(response)

        val event = assertIs<MealSourceEvent.Active>(
            assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events.single(),
        )

        assertEquals("  beet soup  ", event.text)
        assertEquals(41.0, event.reportedCarbsGrams)
        assertEquals(CarbsSource.MANUAL, event.carbsSource)
        assertEquals(analysis, event.analysis)
        assertNull(event.reportedProteinGrams)
        assertNull(event.reportedFatGrams)
        assertEquals(1_785_011_601_293L, event.eventTime.utcEpochMs)
        assertEquals("meal:207", event.externalId)
        assertEquals(1L, event.sourceRevision)
        assertEquals(SourceId.LOCAL_COMPANION, event.source)
    }

    @Test
    fun keepsAbsentMealFieldsNullAndEmptyAnalysisAsEmptyString() = runTest {
        val absent = mealEvent("meal:absent", extra = "")
        val empty = """{"seq":1,"id":"meal:empty","revision":1,"type":"meal",""" +
            """"occurred_at":"2026-07-25T20:33:21.293Z","received_at":"2026-07-29T13:05:33.012Z",""" +
            """"deleted":false,"text":"beet soup","carbs_g":12.5,"carbs_source":"anchor","analysis":""}"""
        val source = sourceReturning(pageJson(nextAfter = 2, events = listOf(absent, empty)))

        val mapped = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events
            .map { assertIs<MealSourceEvent.Active>(it) }

        assertNull(mapped[0].reportedCarbsGrams)
        assertNull(mapped[0].carbsSource)
        assertNull(mapped[0].analysis)
        assertNull(mapped[0].reportedProteinGrams)
        assertNull(mapped[0].reportedFatGrams)
        assertEquals(12.5, mapped[1].reportedCarbsGrams)
        assertEquals(CarbsSource.ANCHOR, mapped[1].carbsSource)
        assertEquals("", mapped[1].analysis)
    }

    @Test
    fun mapsKnownCarbsSourcesAndTreatsUnknownCodeAsNotRecordedWhileKeepingGrams() = runTest {
        val codes = listOf("manual", "preset", "llm", "anchor", "portion-scaled")
        val events = codes.mapIndexed { index, code ->
            mealEvent(
                id = "meal:$index",
                extra = ""","carbs_g":41,"carbs_source":"$code"""",
            )
        }
        val source = sourceReturning(pageJson(nextAfter = 5, events = events))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch
        val mapped = page.events.map { assertIs<MealSourceEvent.Active>(it) }

        assertEquals(0, page.skipped)
        assertEquals(
            listOf(
                CarbsSource.MANUAL,
                CarbsSource.PRESET,
                CarbsSource.LLM,
                CarbsSource.ANCHOR,
                null,
            ),
            mapped.map { it.carbsSource },
        )
        assertEquals(listOf(41.0, 41.0, 41.0, 41.0, 41.0), mapped.map { it.reportedCarbsGrams })
    }

    @Test
    fun ignoresCarbsSourceWhenCarbsGramsAreAbsent() = runTest {
        val event = mealEvent("meal:no-grams", extra = ""","carbs_source":"manual"""")
        val source = sourceReturning(pageJson(nextAfter = 1, events = listOf(event)))

        val meal = assertIs<MealSourceEvent.Active>(
            assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events.single(),
        )

        assertNull(meal.reportedCarbsGrams)
        assertNull(meal.carbsSource)
    }

    @Test
    fun mapsMealReportedProteinAndFatWhenPresentAndNeverParsesAnalysis() = runTest {
        val withMacros = mealEvent(
            id = "meal:macros",
            extra = ""","protein_g":12.5,"fat_g":3""",
        )
        val analysisOnly = mealEvent(
            id = "meal:analysis-only",
            extra = ""","analysis":"PROTEIN: 99 g\nFAT: 88 g"""",
        )
        val source = sourceReturning(pageJson(nextAfter = 2, events = listOf(withMacros, analysisOnly)))

        val mapped = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch.events
            .map { assertIs<MealSourceEvent.Active>(it) }

        assertEquals(12.5, mapped[0].reportedProteinGrams)
        assertEquals(3.0, mapped[0].reportedFatGrams)
        assertNull(mapped[1].reportedProteinGrams)
        assertNull(mapped[1].reportedFatGrams)
        assertEquals("PROTEIN: 99 g\nFAT: 88 g", mapped[1].analysis)
    }

    @Test
    fun skipsMealWithNegativeGramsAndKeepsPageAndCursor() = runTest {
        val good = mealEvent("meal:ok", extra = ""","carbs_g":10,"protein_g":5,"fat_g":2""")
        val badCarbs = mealEvent("meal:bad-carbs", extra = ""","carbs_g":-1""")
        val badProtein = mealEvent("meal:bad-protein", extra = ""","protein_g":-1""")
        val badFat = mealEvent("meal:bad-fat", extra = ""","fat_g":-1""")
        val source = sourceReturning(
            pageJson(nextAfter = 42, hasMore = true, events = listOf(good, badCarbs, badProtein, badFat)),
        )

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch

        assertEquals(LocalEventsCursor(after = 42, pinnedSourceId = TEST_SOURCE_ID), page.nextCursor)
        assertTrue(page.hasMore)
        assertEquals(3, page.skipped)
        val meal = assertIs<MealSourceEvent.Active>(page.events.single())
        assertEquals("meal:ok", meal.externalId)
        assertEquals(10.0, meal.reportedCarbsGrams)
        assertEquals(5.0, meal.reportedProteinGrams)
        assertEquals(2.0, meal.reportedFatGrams)
    }

    @Test
    fun mapsDeletedRecordsOfEveryTypeWithoutReadingMedicalFields() = runTest {
        val common = """"occurred_at":"2026-07-24T22:34:00.000Z",""" +
            """"received_at":"2026-07-24T22:34:01.000Z","deleted":true"""
        val events = listOf(
            """{"seq":1,"id":"glucose:1","revision":2,"type":"glucose",$common}""",
            """{"seq":2,"id":"insulin:1","revision":3,"type":"insulin",$common}""",
            """{"seq":3,"id":"meal:1","revision":4,"type":"meal",$common}""",
        )
        val source = sourceReturning(pageJson(nextAfter = 3, events = events))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch
        val mapped: List<SourceEvent> = page.events

        val deletedGlucose = assertIs<GlucoseSourceEvent.Deleted>(mapped[0])
        val deletedInsulin = assertIs<InsulinSourceEvent.Deleted>(mapped[1])
        val deletedMeal = assertIs<MealSourceEvent.Deleted>(mapped[2])
        assertEquals(0, page.skipped)
        assertTrue(mapped.all { it.isDeleted && it.source == SourceId.LOCAL_COMPANION })
        assertEquals(listOf("glucose:1", "insulin:1", "meal:1"), mapped.map { it.externalId })
        assertEquals(listOf(2L, 3L, 4L), mapped.map { it.sourceRevision })
        assertEquals(1_784_932_440_000L, deletedGlucose.eventTime.utcEpochMs)
        assertEquals(1_784_932_440_000L, deletedInsulin.eventTime.utcEpochMs)
        assertEquals(1_784_932_440_000L, deletedMeal.eventTime.utcEpochMs)
    }

    @Test
    fun ignoresUnknownDeletedEventTypeAndKeepsKnownDeletedEvents() = runTest {
        val common = """"occurred_at":"2026-07-24T22:34:00.000Z",""" +
            """"received_at":"2026-07-24T22:34:01.000Z","deleted":true"""
        val events = listOf(
            """{"seq":1,"id":"note:1","revision":1,"type":"note",$common}""",
            """{"seq":2,"id":"meal:1","revision":2,"type":"meal",$common}""",
        )
        val source = sourceReturning(pageJson(nextAfter = 2, events = events))

        val page = assertIs<PullResult.Page<LocalEventsCursor>>(source.fetchSince(null)).batch
        val event = assertIs<MealSourceEvent.Deleted>(page.events.single())

        assertEquals(1, page.skipped)
        assertEquals("meal:1", event.externalId)
        assertTrue(event.isDeleted)
        assertEquals(2L, event.sourceRevision)
    }

    private fun insulinEvent(
        id: String,
        units: String,
        kind: String,
        product: String,
        revision: Int = 1,
    ): String = """{"seq":1,"id":"$id","revision":$revision,"type":"insulin",""" +
        """"occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-29T13:05:32.980Z",""" +
        """"deleted":false,"units":$units,"kind":"$kind","product":"$product","delivery_status":"delivered"}"""

    private fun mealEvent(id: String, extra: String): String =
        """{"seq":1,"id":"$id","revision":1,"type":"meal",""" +
            """"occurred_at":"2026-07-25T20:33:21.293Z","received_at":"2026-07-29T13:05:33.012Z",""" +
            """"deleted":false,"text":"beet soup"$extra}"""
}
