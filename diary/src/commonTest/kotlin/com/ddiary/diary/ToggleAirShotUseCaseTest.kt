package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ToggleAirShotUseCaseTest {
    private val harness = InsulinTestHarness()
    private val repository = harness.repository
    private val useCase = ToggleAirShotUseCase(harness.service)

    @Test
    fun togglesAirShotOnForManualAndOffForNfcDosesWithoutDuplicateCheck() = runTest {
        val manual = harness.existing(source = SourceId.MANUAL, isAirShot = false)
        val nfc = harness.existing(source = SourceId.NFC_PEN, isAirShot = true)
            .copy(id = "existing-2", externalId = "ext-1")
        repository.existing += listOf(manual, nfc)

        val toggledOn = useCase.toggle(manual, harness.traceId)
        val toggledOff = useCase.toggle(nfc, harness.traceId)

        assertTrue(toggledOn.isAirShot)
        assertEquals(manual.id, toggledOn.id)
        assertEquals(SourceId.MANUAL, toggledOn.source)
        assertFalse(toggledOff.isAirShot)
        assertEquals(nfc.id, toggledOff.id)
        assertEquals(SourceId.NFC_PEN, toggledOff.source)
        assertEquals("ext-1", toggledOff.externalId)
        assertEquals(0, repository.duplicateChecks)
        assertEquals(listOf(toggledOn, toggledOff), repository.updated)
    }
}
