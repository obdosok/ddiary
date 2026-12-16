package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealSourceEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class IngestionRouterTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val eventTime = EventTime(utcEpochMs = 1_699_999_990_000L, utcOffsetSeconds = 0)
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val mealRepository = FakeMealRepository()
    private val catalogRepository = FixedInsulinCatalogRepository(
        listOf(
            InsulinCatalogEntry(
                id = "fiasp",
                name = "Fiasp",
                category = InsulinCategory.BOLUS,
                onset = null,
                peak = null,
                totalDuration = null,
                isBuiltIn = true,
                isHidden = false,
            ),
        ),
    )
    private val router = IngestionRouter(
        glucose = GlucoseEntryService(glucoseRepository, clock, idGenerator, logger),
        insulin = InsulinEntryService(
            repository = insulinRepository,
            catalogRepository = catalogRepository,
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, insulinRepository),
            clock = clock,
            idGenerator = idGenerator,
            logger = logger,
        ),
        meal = MealEntryService(mealRepository, clock, idGenerator, logger),
    )
    private val traceId = TraceId("trace-router")

    @Test
    fun routesEventsByEntityKeepingOrderAndCountsUnknownAsSkipped() = runTest {
        val events = listOf<SourceEvent>(
            glucose("g1"),
            meal("m1"),
            glucose("g2"),
            insulin("i1"),
            unknown(),
        )

        val result = router.route(events, traceId)

        assertEquals(RouteResult(written = 4, ignored = 0, skipped = 1, unmatchedProduct = 0), result)
        assertEquals(
            listOf("g1", "g2"),
            glucoseRepository.importBatches.single().map { (it as GlucoseImportWrite.Active).reading.externalId },
        )
        assertEquals(
            listOf("i1"),
            insulinRepository.importBatches.single().map { (it as InsulinImportWrite.Active).record.externalId },
        )
        assertEquals(
            listOf("m1"),
            mealRepository.importBatches.single().map { (it as MealImportWrite.Active).reading.externalId },
        )
    }

    @Test
    fun doesNotCallServicesWithoutEventsAndSumsTheirSkipsAndUnmatchedProducts() = runTest {
        val result = router.route(
            listOf(glucose("bad", mgDl = -5.0), insulin("unknown-product", product = "Unknown Rapid")),
            traceId,
        )

        assertEquals(RouteResult(written = 1, ignored = 0, skipped = 1, unmatchedProduct = 1), result)
        assertTrue(glucoseRepository.importBatches.isEmpty())
        assertTrue(mealRepository.importBatches.isEmpty())
        assertEquals(1, insulinRepository.importBatches.size)
    }

    @Test
    fun emptyInputReturnsZerosWithoutTouchingAnyRepository() = runTest {
        assertEquals(RouteResult(0, 0, 0, 0), router.route(emptyList(), traceId))
        assertTrue(glucoseRepository.importBatches.isEmpty())
        assertTrue(insulinRepository.importBatches.isEmpty())
        assertTrue(mealRepository.importBatches.isEmpty())
    }

    private fun glucose(externalId: String, mgDl: Double = 120.0): GlucoseSourceEvent =
        GlucoseSourceEvent.Active(
            source = SourceId.LOCAL_COMPANION,
            externalId = externalId,
            sourceRevision = 1,
            eventTime = eventTime,
            mgDl = mgDl,
        )

    private fun insulin(
        externalId: String,
        product: String = "Fiasp",
    ): InsulinSourceEvent = InsulinSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        units = InsulinUnits(4.0),
        kind = InsulinKind.BOLUS,
        product = product,
    )

    private fun meal(externalId: String): MealSourceEvent = MealSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        text = "beet soup",
    )

    private fun unknown(): SourceEvent = object : SourceEvent {
        override val source = SourceId.LOCAL_COMPANION
        override val externalId = "unknown-1"
        override val sourceRevision: Long? = 1
        override val eventTime = this@IngestionRouterTest.eventTime
        override val isDeleted = false
    }
}
