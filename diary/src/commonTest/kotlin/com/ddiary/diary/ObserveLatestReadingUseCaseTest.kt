package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveLatestReadingUseCaseTest {
    @Test
    fun returnsTheNewestVisibleReadingOfAnySource() = runTest {
        val older = reading(id = "older", utcEpochMs = 1_000, source = SourceId.MANUAL)
        val newer = reading(id = "newer", utcEpochMs = 2_000, source = SourceId.CGM_DIRECT)
        val implausible = reading(
            id = "implausible",
            utcEpochMs = 3_000,
            source = SourceId.MANUAL,
            status = GlucosePlausibilityStatus.IMPLAUSIBLE,
        )
        val useCase = ObserveLatestReadingUseCase(
            FixedGlucoseRepository(listOf(older, newer, implausible)),
        )

        assertEquals(newer, useCase().first())
    }

    @Test
    fun isNullWithoutAVisibleReading() = runTest {
        val useCase = ObserveLatestReadingUseCase(FixedGlucoseRepository(emptyList()))

        assertNull(useCase().first())
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        source: SourceId,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(126.0),
        status = status,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = source,
        externalId = null,
        updatedAtMs = 1_000,
    )
}
