package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ObserveBasalScheduleUseCaseTest {
    @Test
    fun emitsTheStoredScheduleAndFollowsSavesOnTheSameFlow() = runTest {
        val repository = FakeBasalScheduleRepository()
        val useCase = ObserveBasalScheduleUseCase(repository)
        val emissions = Channel<BasalSchedule?>(Channel.UNLIMITED)
        backgroundScope.launch {
            useCase().collect { emissions.send(it) }
        }
        runCurrent()
        assertNull(emissions.receive())

        val schedule = BasalSchedule(
            insulinId = "tresiba",
            doses = listOf(ScheduledBasalDose(15 * 60, InsulinUnits(13.75))),
        )
        repository.save(schedule)
        runCurrent()

        assertEquals(schedule, emissions.receive())
    }
}
