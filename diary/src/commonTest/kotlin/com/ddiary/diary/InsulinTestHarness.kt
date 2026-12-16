package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits

internal class InsulinTestHarness(
    val clock: FakeClock = FakeClock(epochMs = 1_700_000_000_000L),
    val idGenerator: SequentialIdGenerator = SequentialIdGenerator(),
    val logger: FakeLogger = FakeLogger(),
    val repository: FakeInsulinRepository = FakeInsulinRepository(),
) {
    private val catalogRepository = FixedInsulinCatalogRepository(
        listOf(
            entry(FIASP, InsulinCategory.BOLUS),
            entry(HUMALOG, InsulinCategory.BOLUS),
            entry(LANTUS, InsulinCategory.BASAL),
        ),
    )
    val service = InsulinEntryService(
        repository = repository,
        catalogRepository = catalogRepository,
        resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, repository),
        clock = clock,
        idGenerator = idGenerator,
        logger = logger,
    )
    val traceId = TraceId("trace-1")
    val baseEventTime = EventTime(utcEpochMs = 1_699_900_000_000L, utcOffsetSeconds = 7200)

    fun input(): InsulinInput = InsulinInput(
        insulinId = FIASP,
        doseUnits = 4.0,
        eventTime = baseEventTime,
        source = SourceId.MANUAL,
    )

    fun existing(
        category: InsulinCategory = InsulinCategory.BOLUS,
        doseUnits: Double = 4.0,
        utcEpochMs: Long = baseEventTime.utcEpochMs,
        source: SourceId = SourceId.MANUAL,
        isAirShot: Boolean = false,
    ) = InsulinRecord(
        id = "existing-1",
        insulinId = if (category == InsulinCategory.BOLUS) FIASP else LANTUS,
        category = category,
        dose = InsulinUnits(doseUnits),
        eventTime = EventTime(utcEpochMs, 7200),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = source,
        externalId = null,
        updatedAtMs = clock.epochMs,
    )

    private fun entry(id: String, category: InsulinCategory) = InsulinCatalogEntry(
        id = id,
        name = id,
        category = category,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = true,
    )

    companion object {
        const val FIASP = "fiasp"
        const val HUMALOG = "humalog"
        const val LANTUS = "lantus"
        const val DUPLICATE_WINDOW_MS = 45 * 60_000L
    }
}
