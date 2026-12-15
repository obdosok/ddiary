package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveDisplayUnitUseCaseTest {
    @Test
    fun emitsTheStoredUnitAndFollowsUpdates() = runTest {
        val repository = FakeSettingsRepository(initial = DisplayUnit.MMOL_L)
        val useCase = ObserveDisplayUnitUseCase(repository)

        assertEquals(DisplayUnit.MMOL_L, useCase().first())

        repository.setDisplayUnit(DisplayUnit.MG_DL)

        assertEquals(DisplayUnit.MG_DL, useCase().first())
    }
}
