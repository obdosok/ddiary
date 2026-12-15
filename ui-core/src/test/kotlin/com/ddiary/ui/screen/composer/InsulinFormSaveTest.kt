package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class InsulinFormSaveTest {
    @Test
    fun aStorageFailureKeepsTheFormAndIsLoggedOnceByTheService() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        repository.saveFailure = IllegalStateException("disk full")
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository), logger = logger)
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSiteSelected(InjectionSite.ARM)
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.insulin.saveErrorVisible)
        assertEquals("4", state.insulin.doseText)
        assertEquals(InjectionSite.ARM, state.insulin.site)
        assertFalse(state.insulin.isSaving)
        assertEquals("diary.insulin_write_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsARedactedError() = runInsulinFormTest {
        val idGenerator = FakeIdGenerator(failureOnCall = 2, failureMessage = "4 U at 13:20")
        val logger = FakeLogger()
        val viewModel = createComposerViewModel(idGenerator = idGenerator, logger = logger)
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.insulin.saveErrorVisible)
        val record = logger.records.single()
        assertEquals("ui.insulin_save_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
        assertFalse(assertNotNull(record.error).stackTrace.contains("4 U"))
    }

    @Test
    fun aDoubleTapWhileSavingWritesOneRecord() = runInsulinFormTest {
        val repository = FakeInsulinRepository()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.insulin.isSaving)
        viewModel.insulinForm.onSaveClicked()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, repository.saved.size)
    }
}
