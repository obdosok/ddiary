package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits

internal class InsulinTestHarness(
    val clock: FakeClock = FakeClock(epochMs = 1_700_000_000_000L),
    val idGenerator: SequentialIdGenerator = SequentialIdGenerator(),
    val logger: FakeLogger = FakeLogger(),
    val repository: FakeInsulinRepository = FakeInsulinRepository(),
) {
    val service = InsulinEntryService(
        repository,
        FixedInsulinCatalogRepository(listOf(entry(FIASP, InsulinCategory.BOLUS), entry(LANTUS, InsulinCategory.BASAL))),
        clock,
        idGenerator,
        logger,
    )
    val traceId = TraceId("trace-1")
    val baseEventTime = EventTime(utcEpochMs = 1_699_900_000_000L, utcOffsetSeconds = 7200)

    fun input(
        doseUnits: Double = 4.0,
        insulinId: String = FIASP,
        eventTime: EventTime = baseEventTime,
        source: SourceId = SourceId.MANUAL,
        externalId: String? = null,
        injectionSite: InjectionSite? = null,
        injectionSide: InjectionSide? = null,
        isAirShot: Boolean = false,
        duplicateConfirmed: Boolean = false,
    ) = InsulinInput(
        insulinId,
        doseUnits,
        eventTime,
        source,
        externalId,
        injectionSite,
        injectionSide,
        isAirShot,
        duplicateConfirmed,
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
        const val LANTUS = "lantus"
        const val DUPLICATE_WINDOW_MS = 45 * 60_000L
    }
}
