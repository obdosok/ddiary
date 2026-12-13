package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveGlucoseReadingsUseCaseTest {
    @Test
    fun forwardsRepositoryReadingsUnchanged() = runTest {
        val reading = reading(id = "a")
        val useCase = ObserveGlucoseReadingsUseCase(FixedGlucoseRepository(listOf(reading)))

        assertEquals(listOf(reading), useCase().first())
    }

    @Test
    fun neverReordersTheRepositoryObservation() = runTest {
        val later = reading(id = "b", utcEpochMs = 2_000)
        val earlier = reading(id = "a", utcEpochMs = 1_000)
        val useCase = ObserveGlucoseReadingsUseCase(FixedGlucoseRepository(listOf(later, earlier)))

        assertEquals(listOf("b", "a"), useCase().first().map { it.id })
    }

    @Test
    fun forwardsOnlyTheStandardObservation() = runTest {
        val visible = reading(id = "visible")
        val auditOnly = reading(id = "audit")
        val useCase = ObserveGlucoseReadingsUseCase(
            FixedGlucoseRepository(readings = listOf(visible), auditReadings = listOf(auditOnly)),
        )

        assertEquals(listOf("visible"), useCase().first().map { it.id })
    }

    private fun reading(id: String, utcEpochMs: Long = 1_000): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(126.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 1_000,
    )
}
