package com.ddiary.ui.screen.composer

import com.ddiary.ui.screen.manualglucose.FakeClock
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComposerTimeChipLaterTest {
    @Test
    fun laterChipsUndoAStepTooFarBackOfANewRecordAndClampToNow() = runActivityTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val viewModel = createComposerViewModel(clock = clock)
        viewModel.onOpened()
        viewModel.timeChip.onEarlierClicked(30)
        viewModel.timeChip.onEarlierClicked(30)
        viewModel.timeChip.onLaterClicked(30)
        assertEquals(LocalTime.of(11, 30), viewModel.state.value.time.selected.localDateTime().toLocalTime())
        assertTrue(viewModel.state.value.time.changed)
        assertFalse(viewModel.state.value.time.futureClamped)

        viewModel.timeChip.onLaterClicked(30)
        viewModel.timeChip.onLaterClicked(10)
        val clamped = viewModel.state.value.time
        assertEquals(clock.epochMs, clamped.selected.utcEpochMs)
        assertTrue(clamped.futureClamped)
    }

    @Test
    fun aLaterShiftOfANewRecordKeepsTheDevicesLocalOffset() = runActivityTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val viewModel = createComposerViewModel(clock = clock)
        viewModel.onOpened()
        viewModel.timeChip.onEarlierClicked(30)
        viewModel.timeChip.onLaterClicked(10)
        assertEquals(clock.currentUtcOffsetSeconds(), viewModel.state.value.time.selected.utcOffsetSeconds)
    }
}
