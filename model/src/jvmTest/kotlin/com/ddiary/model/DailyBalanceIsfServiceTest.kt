package com.ddiary.model

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.LogEventCode
import com.ddiary.common.Severity
import com.ddiary.dataf.ModelProfile
import com.ddiary.diary.GlucoseSample
import com.ddiary.diary.GlucoseSampleReadRepository
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

private class FakeSamples : GlucoseSampleReadRepository {
    var samples: List<GlucoseSample> = emptyList()
    var failure: Throwable? = null
    val requests = mutableListOf<LongRange>()

    override suspend fun readAutomaticSamplesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): List<GlucoseSample> {
        requests += fromUtcEpochMs until toUtcEpochMs
        failure?.let { throw it }
        return samples.filter { it.utcEpochMs >= fromUtcEpochMs && it.utcEpochMs < toUtcEpochMs }
    }
}

class DailyBalanceIsfServiceTest {
    private val now = Instant.parse("2026-12-10T12:00:00Z").toEpochMilli()
    private val lastStart = Instant.parse("2026-12-09T04:00:00Z").toEpochMilli()
    private val insulin = FakeInsulinRange()
    private val meals = FakeMeals()
    private val samples = FakeSamples()
    private val profile = FakeProfile().apply { profile = ModelProfile(68.5, null, null, null) }
    private val logger = RecordingLogger()
    private val utc = object : LocalOffsetResolver {
        override fun offsetSecondsAt(utcEpochMs: Long) = 0
    }
    private val sources = DailyBalanceSources(insulin, meals, samples, profile)
    private val service = DailyBalanceIsfService(sources, utc, logger, CountingIdGenerator())

    private fun fillLastDay() {
        samples.samples = (0..96).map {
            val time = lastStart + it * HOUR / 4
            GlucoseSample(time, 0, GlucoseValue.fromMgDl(120.0), GlucosePlausibilityStatus.OK)
        }
        meals.readings = listOf(mealReading(lastStart + HOUR, 200.0))
        insulin.records = listOf(insulinRecord(lastStart + HOUR, 20.0))
    }

    @Test
    fun theSeriesHas90DaysReadWindowByWindowWithTheCarbFactorFromTheWeight() = runTest {
        fillLastDay()
        val series = service.seriesAt(now)!!
        assertEquals(90, series.size)
        assertEquals(40.0, series.last().isfMgDlPerU!!, 1e-9) // 200 g * 274 / 68.5 kg / 20 U
        assertEquals(99, samples.requests.size)
        assertTrue(samples.requests.all { it.last - it.first <= DAY + 4 * HOUR })
    }

    @Test
    fun aManualCarbFactorWins() = runTest {
        fillLastDay()
        profile.profile = ModelProfile(68.5, null, 3.0, null)
        assertEquals(30.0, service.seriesAt(now)!!.last().isfMgDlPerU!!, 1e-9)
    }

    @Test
    fun withoutACarbFactorThereIsNoSeriesAndNoGlucoseRead() = runTest {
        profile.profile = ModelProfile(null, null, null, null)
        assertNull(service.seriesAt(now))
        assertTrue(samples.requests.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    private suspend fun assertFailure(reason: ModelSnapshotException.Reason, code: String) {
        val failure = assertFailsWith<ModelSnapshotException> { service.seriesAt(now) }
        assertEquals(reason, failure.reason)
        val record = logger.records.single()
        assertEquals(LogEventCode(code), record.eventCode)
        assertEquals(Severity.ERROR, record.severity)
        assertFalse(record.toString().contains("secret"))
    }

    @Test
    fun anInsulinReadFailureIsLoggedOnceWithoutValues() = runTest {
        insulin.failure = IllegalStateException("secret 7.5 U")
        assertFailure(ModelSnapshotException.Reason.DIARY_READ_FAILED, "model.diary_read_failed")
    }

    @Test
    fun aMealReadFailureIsLoggedOnce() = runTest {
        meals.failure = IllegalStateException("secret")
        assertFailure(ModelSnapshotException.Reason.DIARY_READ_FAILED, "model.diary_read_failed")
    }

    @Test
    fun aGlucoseReadFailureIsLoggedOnce() = runTest {
        samples.failure = IllegalStateException("secret 250")
        assertFailure(ModelSnapshotException.Reason.DIARY_READ_FAILED, "model.diary_read_failed")
    }

    @Test
    fun aProfileReadFailureIsLoggedOnce() = runTest {
        profile.profileFailure = IllegalStateException("secret")
        assertFailure(ModelSnapshotException.Reason.PROFILE_READ_FAILED, "model.profile_read_failed")
    }

    @Test
    fun cancellationPassesThroughUnlogged() = runTest {
        samples.failure = CancellationException("stop")
        assertFailsWith<CancellationException> { service.seriesAt(now) }
        assertTrue(logger.records.isEmpty())
    }
}
