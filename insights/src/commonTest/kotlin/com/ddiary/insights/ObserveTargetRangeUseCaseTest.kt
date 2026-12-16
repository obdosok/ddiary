package com.ddiary.insights

import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveTargetRangeUseCaseTest {
    @Test
    fun unsetRangeFallsBackToDefault() = runTest {
        val useCase = ObserveTargetRangeUseCase(FakeLevelBSettingsStore())

        assertEquals(TargetRange.DEFAULT, useCase().first())
    }

    @Test
    fun savedRangeIsEmitted() = runTest {
        val store = FakeLevelBSettingsStore()
        val range = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(160.0))
        store.saveTargetRange(range)
        val useCase = ObserveTargetRangeUseCase(store)

        assertEquals(range, useCase().first())
    }
}
