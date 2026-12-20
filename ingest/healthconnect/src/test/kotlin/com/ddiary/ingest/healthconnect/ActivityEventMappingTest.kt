package com.ddiary.ingest.healthconnect

import androidx.health.connect.client.records.ExerciseSessionRecord as Ex
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ActivityEventMappingTest {
    private val end = T0 + DAY

    @Test
    fun `averages two records in one minute`() {
        val records = listOf(
            hr("a.app", 3_600, T0 + 1_000 to 60L),
            hr("a.app", 3_600, T0 + 30_000 to 80L),
        )
        val samples = heartRateMinutes(records, T0, end)
        assertEquals(1, samples.size)
        val sample = samples.single()
        assertEquals(70.0, sample.value)
        assertEquals(ActivityMetric.HEART_RATE, sample.metric)
        assertEquals(SourceId.HEALTH_CONNECT, sample.source)
        assertEquals("a.app", sample.sourceChannel)
        assertEquals(EventTime(T0, 3_600), sample.minuteStart)
    }

    @Test
    fun `sample on the minute boundary starts the next minute`() {
        val samples = heartRateMinutes(
            listOf(hr("a", 0, T0 + 59_999 to 60L, T0 + 60_000 to 100L)),
            T0,
            end,
        )
        assertEquals(listOf(T0, T0 + 60_000), samples.map { it.minuteStart.utcEpochMs })
        assertEquals(listOf(60.0, 100.0), samples.map { it.value })
    }

    @Test
    fun `samples outside the range are ignored`() {
        val samples = heartRateMinutes(listOf(hr("a", 0, T0 - 1 to 60L, T0 + 60_000 to 70L)), T0, T0 + 60_000)
        assertEquals(emptyList(), samples)
    }

    @Test
    fun `mixed origins use the origin with most samples and its offset`() {
        val records = listOf(
            hr("z.watch", 7_200, T0 + 1_000 to 90L),
            hr("b.band", -3_600, T0 + 2_000 to 60L, T0 + 3_000 to 70L),
        )
        val sample = heartRateMinutes(records, T0, end).single()
        assertEquals("b.band", sample.sourceChannel)
        assertEquals(-3_600, sample.minuteStart.utcOffsetSeconds)
        assertEquals((90 + 60 + 70) / 3.0, sample.value)
    }

    @Test
    fun `equal origin counts pick the smaller package name`() {
        val records = listOf(hr("z", 0, T0 to 90L), hr("b", 0, T0 + 1_000 to 60L))
        assertEquals("b", heartRateMinutes(records, T0, end).single().sourceChannel)
    }

    @Test
    fun `steps become one sample per non-empty bucket without channel`() {
        val samples = stepMinutes(
            listOf(
                HcStepsMinute(T0, 3_600, 42),
                HcStepsMinute(T0 + 60_000, 3_600, 0),
                HcStepsMinute(T0 + 120_000, 0, 7),
            ),
        )
        assertEquals(listOf(42.0, 7.0), samples.map { it.value })
        assertEquals(EventTime(T0 + 120_000, 0), samples[1].minuteStart)
        assertEquals(ActivityMetric.STEPS, samples[0].metric)
        assertNull(samples[0].sourceChannel)
        assertEquals(SourceId.HEALTH_CONNECT, samples[0].source)
    }

    @Test
    fun `exercise types map to activity types`() {
        val expected = mapOf(
            Ex.EXERCISE_TYPE_WALKING to ActivityType.WALKING,
            Ex.EXERCISE_TYPE_RUNNING to ActivityType.RUNNING,
            Ex.EXERCISE_TYPE_RUNNING_TREADMILL to ActivityType.RUNNING,
            Ex.EXERCISE_TYPE_BIKING to ActivityType.CYCLING,
            Ex.EXERCISE_TYPE_BIKING_STATIONARY to ActivityType.CYCLING,
            Ex.EXERCISE_TYPE_SWIMMING_POOL to ActivityType.SWIMMING,
            Ex.EXERCISE_TYPE_SWIMMING_OPEN_WATER to ActivityType.SWIMMING,
            Ex.EXERCISE_TYPE_STRENGTH_TRAINING to ActivityType.STRENGTH,
            Ex.EXERCISE_TYPE_WEIGHTLIFTING to ActivityType.STRENGTH,
            Ex.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to ActivityType.INTERVAL,
            Ex.EXERCISE_TYPE_YOGA to ActivityType.OTHER,
            Ex.EXERCISE_TYPE_OTHER_WORKOUT to ActivityType.OTHER,
            9_999 to ActivityType.OTHER,
        )
        expected.forEach { (sdkType, type) -> assertEquals(type, mapExerciseType(sdkType), "type $sdkType") }
    }

    @Test
    fun `session keeps id offset and prefers notes over title`() {
        val event = sessionEvent(session("hc-1", T0, Ex.EXERCISE_TYPE_RUNNING, title = "Morning", notes = "Easy"))
        assertEquals("hc-1", event.externalId)
        assertEquals(EventTime(T0, 3_600), event.start)
        assertEquals(T0 + 1_800_000L, event.endUtcMs)
        assertEquals(ActivityType.RUNNING, event.type)
        assertEquals("Easy", event.note)
        assertNull(event.intensity)
        assertEquals(SourceId.HEALTH_CONNECT, event.source)
    }

    @Test
    fun `session falls back to title then null`() {
        assertEquals("Morning", sessionEvent(session("a", T0, title = "Morning", notes = " ")).note)
        assertNull(sessionEvent(session("b", T0)).note)
    }
}
