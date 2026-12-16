package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveHomeUseCaseTest {
    private val clock = FakeClock(epochMs = NOW)
    private val glucose = FakeGlucoseRepository()
    private val insulin = FakeInsulinRepository()
    private val useCase = ObserveHomeUseCase(glucose, insulin, clock)

    @Test
    fun emptyDiaryYieldsEmptyHome() = runTest {
        val home = useCase().first()

        assertNull(home.latestGlucose)
        assertNull(home.latestManualGlucose)
        assertNull(home.lastInsulin)
        assertEquals(0.0, home.insulinLast24h.units)
        assertTrue(home.latestRecords.isEmpty())
    }

    @Test
    fun lastInsulinAndTotalExcludeAirShots() = runTest {
        insulin.emitDoses(
            listOf(
                dose("air-shot-newest", NOW - 1_000L, doseUnits = 0.5, isAirShot = true),
                dose("last", NOW - 22 * MINUTE_MS, doseUnits = 4.0),
                dose("older", NOW - 2 * HOUR_MS, doseUnits = 14.0),
            ),
        )

        val home = useCase().first()

        assertEquals("last", home.lastInsulin?.id)
        assertEquals(18.0, home.insulinLast24h.units)
        assertEquals(listOf("last", "older"), home.latestRecords.map { (it as HomeRecord.Insulin).record.id })
    }

    @Test
    fun twentyFourHourWindowIncludesBothEndsAndExcludesOutside() = runTest {
        insulin.emitDoses(
            listOf(
                dose("too-old", NOW - 24 * HOUR_MS - 1, doseUnits = 1.0),
                dose("start-edge", NOW - 24 * HOUR_MS, doseUnits = 2.0),
                dose("inside", NOW - 12 * HOUR_MS, doseUnits = 4.0),
                dose("end-edge", NOW, doseUnits = 8.0),
                dose("after-now", NOW + 1, doseUnits = 16.0),
            ),
        )

        val home = useCase().first()

        assertEquals(14.0, home.insulinLast24h.units)
    }

    @Test
    fun totalSumsDecimalDosesWithoutFloatingPointDrift() = runTest {
        insulin.emitDoses(
            listOf(
                dose("a", NOW - 3 * HOUR_MS, doseUnits = 0.1),
                dose("b", NOW - 2 * HOUR_MS, doseUnits = 0.2),
                dose("c", NOW - HOUR_MS, doseUnits = 1.1),
            ),
        )

        val home = useCase().first()

        assertEquals(1.4, home.insulinLast24h.units)
    }

    @Test
    fun latestRecordsMixGlucoseAndInsulinByUtcInstantNotLocalTimeAndKeepThree() = runTest {
        // Local wall-clock times would order 10:00+02:00 (12:00 local) before the newer UTC rows.
        glucose.emit(
            listOf(
                reading("glucose-10-utc", NOW - 2 * HOUR_MS, SourceId.MANUAL, offsetSeconds = 7_200),
                reading("glucose-11-utc", NOW - HOUR_MS, SourceId.MANUAL, offsetSeconds = 3_600),
                reading("cgm-newest", NOW - 1_000L, SourceId.CGM_DIRECT),
            ),
        )
        insulin.emitDoses(
            listOf(
                dose("insulin-09-utc", NOW - 3 * HOUR_MS, offsetSeconds = 7_200),
                dose("insulin-10-30-utc", NOW - 90 * MINUTE_MS, offsetSeconds = -18_000),
            ),
        )

        val home = useCase().first()

        assertEquals("cgm-newest", home.latestGlucose?.id)
        assertEquals("glucose-11-utc", home.latestManualGlucose?.id)
        assertEquals(
            listOf("glucose-11-utc", "insulin-10-30-utc", "glucose-10-utc"),
            home.latestRecords.map { record ->
                when (record) {
                    is HomeRecord.Glucose -> record.reading.id
                    is HomeRecord.Insulin -> record.record.id
                }
            },
        )
    }

    @Test
    fun latestGlucoseIsTheNewestStandardVisibleReadingOfAnySource() = runTest {
        glucose.emit(
            listOf(
                reading("companion-older", NOW - 10 * MINUTE_MS, SourceId.LOCAL_COMPANION),
                reading("manual-newer", NOW - 5 * MINUTE_MS, SourceId.MANUAL),
                reading(
                    "implausible-newest",
                    NOW - 1_000L,
                    SourceId.LOCAL_COMPANION,
                    status = GlucosePlausibilityStatus.IMPLAUSIBLE,
                ),
            ),
        )

        val home = useCase().first()

        assertEquals("manual-newer", home.latestGlucose?.id)
        assertEquals("manual-newer", home.latestManualGlucose?.id)
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        source: SourceId,
        offsetSeconds: Int = 0,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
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
        doseUnits: Double = 4.0,
        offsetSeconds: Int = 0,
        isAirShot: Boolean = false,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(doseUnits),
        eventTime = EventTime(utcEpochMs, offsetSeconds),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val NOW = 1_800_000_000_000L
    }
}
