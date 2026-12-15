package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ObserveDisplayUnitUseCaseTest {
    @Test
    fun emitsTheStoredUnitAndFollowsUpdatesOnTheSameFlow() = runTest {
        val repository = FakeSettingsRepository(initial = DisplayUnit.MMOL_L)
        val useCase = ObserveDisplayUnitUseCase(repository)
        val emissions = Channel<DisplayUnit>(Channel.UNLIMITED)
        backgroundScope.launch {
            useCase().collect { emissions.send(it) }
        }
        runCurrent()
        assertEquals(DisplayUnit.MMOL_L, emissions.receive())

        repository.setDisplayUnit(DisplayUnit.MG_DL)
        runCurrent()

        assertEquals(DisplayUnit.MG_DL, emissions.tryReceive().getOrNull())
    }
}
