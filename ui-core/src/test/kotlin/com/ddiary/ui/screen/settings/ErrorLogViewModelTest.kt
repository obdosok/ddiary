package com.ddiary.ui.screen.settings

import com.ddiary.common.LogEventCode
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ErrorLogViewModelTest {
    private val records = listOf(
        logRecord(traceId = "trace-a", severity = Severity.ERROR),
        logRecord(traceId = "trace-b", severity = Severity.WARN),
        logRecord(traceId = "trace-a", severity = Severity.INFO),
        logRecord(traceId = "trace-c", severity = Severity.DEBUG),
    )

    @Test
    fun showsProblemsByDefaultAndEverythingUnderAll() = runLogTest {
        val viewModel = ErrorLogHarness(records).viewModel()
        advanceUntilIdle()

        assertEquals(listOf(Severity.ERROR, Severity.WARN), viewModel.state.value.rows.map { it.record.severity })
        viewModel.onFilterSelected(ErrorLogFilter.ALL)
        assertEquals(4, viewModel.state.value.rows.size)
    }

    @Test
    fun showThisTraceReplacesTheFilterAndClearingRestoresIt() = runLogTest {
        val viewModel = ErrorLogHarness(records).viewModel()
        advanceUntilIdle()
        viewModel.onFilterSelected(ErrorLogFilter.PROBLEMS)

        viewModel.onShowTraceClicked(TraceId("trace-a"))
        assertEquals(listOf(Severity.ERROR, Severity.INFO), viewModel.state.value.rows.map { it.record.severity })

        viewModel.onTraceFilterCleared()
        assertNull(viewModel.state.value.traceFilter)
        assertEquals(ErrorLogFilter.PROBLEMS, viewModel.state.value.filter)
        assertEquals(2, viewModel.state.value.rows.size)
    }

    @Test
    fun tappingARowExpandsItAndTappingAgainCollapsesIt() = runLogTest {
        val viewModel = ErrorLogHarness(records).viewModel()
        advanceUntilIdle()

        viewModel.onRowClicked(1)
        assertEquals(1, viewModel.state.value.expandedIndex)
        viewModel.onRowClicked(1)
        assertNull(viewModel.state.value.expandedIndex)
    }

    @Test
    fun aReadFailureLogsOnceAndRetryReloads() = runLogTest {
        val harness = ErrorLogHarness(records)
        harness.history.readFailure = IllegalStateException("disk")
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.readFailed)
        assertFalse(viewModel.state.value.isLoading)
        val logged = harness.logger.records.single()
        assertEquals(LogEventCode("ui.log_read_failed"), logged.eventCode)
        assertEquals(Severity.ERROR, logged.severity)
        assertEquals(RedactedError.from(IllegalStateException("disk")).typeName, logged.error?.typeName)

        harness.history.readFailure = null
        viewModel.onRetryLoad()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.readFailed)
        assertEquals(2, viewModel.state.value.rows.size)
        assertEquals(1, harness.logger.records.size)
    }

    @Test
    fun exportsOnlyOnTapAndOffersTheFileToShare() = runLogTest {
        val harness = ErrorLogHarness(records)
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        assertTrue(harness.history.exportedNames.isEmpty())

        viewModel.onShareClicked()
        advanceUntilIdle()

        assertEquals(listOf("ddiary-log-20261213-1200.txt"), harness.history.exportedNames)
        assertEquals(ErrorLogUiEffect.Share(File("ddiary-log-20261213-1200.txt")), viewModel.effects.first())
        assertFalse(viewModel.state.value.exportFailed)
    }

    @Test
    fun anExportFailureShowsTheMessageLogsOnceAndSharesNothing() = runLogTest {
        val harness = ErrorLogHarness(records)
        harness.history.exportFailure = java.io.IOException("full")
        val viewModel = harness.viewModel()
        advanceUntilIdle()

        viewModel.onShareClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.exportFailed)
        assertFalse(viewModel.state.value.isExporting)
        assertEquals(LogEventCode("ui.log_export_failed"), harness.logger.records.single().eventCode)
    }

    private fun runLogTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
