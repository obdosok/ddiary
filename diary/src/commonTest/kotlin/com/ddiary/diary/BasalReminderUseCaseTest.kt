package com.ddiary.diary

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class BasalReminderUseCaseTest {
    private val clock = FakeClock(epochMs = DAY_START)
    private val scheduleRepository = FakeBasalScheduleRepository()
    private val insulinRepository = FakeInsulinRepository()

    @Test
    fun noScheduleYieldsNoReminder() = runTest {
        clock.epochMs = utcMs(0, 15 * 60)

        assertNull(reminderFlow().first())
    }

    @Test
    fun beforeTheWindowYieldsNoReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(listOf(record("previous-day", utcMs(-1, 15 * 60))))
        clock.epochMs = utcMs(0, 13 * 60 + 59)

        assertNull(reminderFlow().first())
    }

    @Test
    fun exactlyOneHourBeforeYieldsReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60, 14.0)))
        clock.epochMs = utcMs(0, 14 * 60)

        val reminder = reminderFlow().first()

        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminder?.scheduledAt)
        assertEquals(15 * 60, reminder?.localMinuteOfDay)
        assertEquals("tresiba", reminder?.insulinId)
        assertEquals(14.0, reminder?.standardDose?.units)
    }

    @Test
    fun atAndAfterScheduledTimeStillShowsTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))

        clock.epochMs = utcMs(0, 15 * 60)
        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)

        clock.epochMs = utcMs(0, 15 * 60 + 30)
        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun twoDosesCreateTwoWindowsAndFirstEndsWhenSecondOpens() = runTest {
        scheduleRepository.emit(schedule(dose(8 * 60, 10.0), dose(20 * 60, 12.0)))

        clock.epochMs = utcMs(0, 8 * 60 + 30)
        assertEquals(EventTime(utcMs(0, 8 * 60), 0), reminderFlow().first()?.scheduledAt)

        insulinRepository.emitDoses(listOf(record("morning", utcMs(0, 8 * 60 + 15))))
        clock.epochMs = utcMs(0, 18 * 60 + 59)
        assertNull(reminderFlow().first())

        clock.epochMs = utcMs(0, 19 * 60)
        assertEquals(EventTime(utcMs(0, 20 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun doseLoggedInTheWindowClearsTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(listOf(record("basal", utcMs(0, 15 * 60 + 5))))
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertNull(reminderFlow().first())
    }

    @Test
    fun doseAtWindowOpenClearsTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(listOf(record("basal", utcMs(0, 14 * 60))))
        clock.epochMs = utcMs(0, 15 * 60)

        assertNull(reminderFlow().first())
    }

    @Test
    fun doseLoggedBeforeTheWindowDoesNotClearIt() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(listOf(record("early", utcMs(0, 13 * 60 + 59))))
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun airShotDoesNotClearTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(record("air-shot", utcMs(0, 14 * 60 + 30), isAirShot = true)),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun bolusDoesNotClearTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(record("bolus", utcMs(0, 14 * 60 + 30), category = InsulinCategory.BOLUS)),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun nfcBasalDoseClearsTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(record("nfc", utcMs(0, 14 * 60 + 30), source = SourceId.NFC_PEN)),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertNull(reminderFlow().first())
    }

    @Test
    fun importedCompanionBasalDoseInsideTheWindowClearsTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(record("companion", utcMs(0, 14 * 60 + 30), source = SourceId.LOCAL_COMPANION)),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertNull(reminderFlow().first())
    }

    @Test
    fun importedCompanionBasalDoseBeforeTheWindowDoesNotClearIt() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(record("companion-early", utcMs(0, 13 * 60 + 59), source = SourceId.LOCAL_COMPANION)),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun importedCompanionAirShotOrPrimeDoesNotClearTheReminder() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(
                record(
                    "companion-prime",
                    utcMs(0, 14 * 60 + 30),
                    isAirShot = true,
                    source = SourceId.LOCAL_COMPANION,
                ),
            ),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertEquals(EventTime(utcMs(0, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun qualifyingBasalDoseClearsTheWindowRegardlessOfInsulinId() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(
            listOf(record("other-insulin", utcMs(0, 14 * 60 + 30)).copy(insulinId = "lantus")),
        )
        clock.epochMs = utcMs(0, 15 * 60 + 10)

        assertNull(reminderFlow().first())
    }

    @Test
    fun nextDayOpensANewWindow() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(listOf(record("today", utcMs(0, 15 * 60 + 5))))

        clock.epochMs = utcMs(0, 15 * 60 + 10)
        assertNull(reminderFlow().first())

        clock.epochMs = utcMs(1, 14 * 60)
        assertEquals(EventTime(utcMs(1, 15 * 60), 0), reminderFlow().first()?.scheduledAt)
    }

    @Test
    fun springForwardGapMovesTheScheduledTimeForward() = runTest {
        val resolver = FakeLocalOffsetResolver(
            transitionEpochMs = SPRING_TRANSITION_MS,
            offsetBefore = 3_600,
            offsetFrom = 7_200,
        )
        scheduleRepository.emit(schedule(dose(2 * 60 + 30)))
        val todayOpen = SPRING_DAY_START + 30 * MINUTE_MS
        val todayScheduled = SPRING_DAY_START + 90 * MINUTE_MS
        insulinRepository.emitDoses(listOf(record("yesterday", todayScheduled - DAY_MS)))

        clock.epochMs = todayOpen - 1
        assertNull(reminderFlow(resolver).first())

        clock.epochMs = todayOpen
        val reminder = reminderFlow(resolver).first()

        assertEquals(EventTime(todayScheduled, 7_200), reminder?.scheduledAt)
        assertEquals(3, reminder?.scheduledAt?.hour)
        assertEquals(30, reminder?.scheduledAt?.minute)
        assertEquals(2 * 60 + 30, reminder?.localMinuteOfDay)
    }

    @Test
    fun fallBackAmbiguousTimeTakesTheEarlierInstant() = runTest {
        val resolver = FakeLocalOffsetResolver(
            transitionEpochMs = FALL_TRANSITION_MS,
            offsetBefore = 7_200,
            offsetFrom = 3_600,
        )
        scheduleRepository.emit(schedule(dose(2 * 60 + 30)))
        val earlierScheduled = FALL_DAY_START + 30 * MINUTE_MS

        clock.epochMs = earlierScheduled
        val earlierReminder = reminderFlow(resolver).first()
        assertEquals(EventTime(earlierScheduled, 7_200), earlierReminder?.scheduledAt)

        clock.epochMs = FALL_DAY_START + 90 * MINUTE_MS
        assertEquals(EventTime(earlierScheduled, 7_200), reminderFlow(resolver).first()?.scheduledAt)
    }

    @Test
    fun scheduleChangesReEmit() = runTest {
        clock.epochMs = utcMs(0, 15 * 60)
        val emissions = mutableListOf<BasalReminder?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            reminderFlow().collect { emissions += it }
        }

        assertNull(emissions.last())
        scheduleRepository.emit(schedule(dose(15 * 60)))
        assertEquals(15 * 60, emissions.last()?.localMinuteOfDay)
        scheduleRepository.emit(null)
        assertNull(emissions.last())
        job.cancel()
    }

    @Test
    fun refreshReevaluatesTheClockAcrossWindowEdges() = runTest {
        scheduleRepository.emit(schedule(dose(15 * 60)))
        insulinRepository.emitDoses(listOf(record("previous-day", utcMs(-1, 15 * 60))))
        clock.epochMs = utcMs(0, 13 * 60 + 59)
        val refresh = MutableStateFlow(0L)
        val emissions = mutableListOf<BasalReminder?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            reminderFlow(refresh = refresh).collect { emissions += it }
        }

        assertNull(emissions.last())

        clock.epochMs = utcMs(0, 14 * 60)
        refresh.value = 1
        assertEquals(EventTime(utcMs(0, 15 * 60), 0), emissions.last()?.scheduledAt)

        clock.epochMs = utcMs(1, 14 * 60)
        refresh.value = 2
        assertEquals(EventTime(utcMs(1, 15 * 60), 0), emissions.last()?.scheduledAt)
        job.cancel()
    }

    @Test
    fun reminderCarriesTheUserStandardDoseUnchanged() = runTest {
        val standardDose = InsulinUnits(13.7)
        scheduleRepository.emit(
            BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, standardDose))),
        )
        clock.epochMs = utcMs(0, 15 * 60)

        val reminder = reminderFlow().first()

        assertEquals("tresiba", reminder?.insulinId)
        assertEquals(standardDose, reminder?.standardDose)
        assertEquals(13.7, reminder?.standardDose?.units)
    }

    private fun reminderFlow(
        resolver: LocalOffsetResolver = FakeLocalOffsetResolver(),
        refresh: Flow<Long> = flowOf(0L),
    ): Flow<BasalReminder?> = BasalReminderUseCase(
        scheduleRepository = scheduleRepository,
        insulinRepository = insulinRepository,
        clock = clock,
        offsetResolver = resolver,
    )(refresh)

    private fun schedule(vararg doses: ScheduledBasalDose): BasalSchedule =
        BasalSchedule("tresiba", doses.toList())

    private fun dose(localMinuteOfDay: Int, units: Double = 14.0): ScheduledBasalDose =
        ScheduledBasalDose(localMinuteOfDay, InsulinUnits(units))

    private fun record(
        id: String,
        utcEpochMs: Long,
        category: InsulinCategory = InsulinCategory.BASAL,
        isAirShot: Boolean = false,
        source: SourceId = SourceId.MANUAL,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "tresiba",
        category = category,
        dose = InsulinUnits(14.0),
        eventTime = EventTime(utcEpochMs, 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun utcMs(dayOffset: Long, minuteOfDay: Int): Long =
        DAY_START + dayOffset * DAY_MS + minuteOfDay * MINUTE_MS

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS

        // 2026-12-15T00:00:00Z
        const val DAY_START = 1_797_292_800_000L

        // Europe/Berlin spring-forward: 2026-03-29T01:00:00Z, 02:00 -> 03:00 local.
        const val SPRING_DAY_START = 1_774_742_400_000L
        const val SPRING_TRANSITION_MS = 1_774_746_000_000L

        // Europe/Berlin fall-back: 2026-10-25T01:00:00Z, 03:00 -> 02:00 local.
        const val FALL_DAY_START = 1_792_886_400_000L
        const val FALL_TRANSITION_MS = 1_792_890_000_000L
    }
}
