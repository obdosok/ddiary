package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class PenManagementUseCasesTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val pen = RememberedPen("SERIAL-1234", "NovoPen 6", "fiasp", 1_699_000_000_000L)
    private val registry = FakePenRegistry(listOf(pen))
    private val catalog = FixedInsulinCatalogRepository(
        listOf(
            entry("fiasp", InsulinCategory.BOLUS),
            entry("novorapid", InsulinCategory.BOLUS),
            entry("old", InsulinCategory.BOLUS, isHidden = true),
        ),
    )
    private val traceId = TraceId("trace-1")

    private fun entry(id: String, category: InsulinCategory, isHidden: Boolean = false) = InsulinCatalogEntry(
        id = id,
        name = id,
        category = category,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = true,
        isHidden = isHidden,
    )

    @Test
    fun observesTheRememberedPens() = runTest {
        assertEquals(listOf(pen), ObservePensUseCase(registry)().first())
    }

    @Test
    fun changesTheInsulinToAVisibleCatalogEntry() = runTest {
        val result = ChangePenInsulinUseCase(registry, catalog, clock, logger)(pen.serial, "novorapid", traceId)

        assertEquals(ChangePenInsulinResult.Changed, result)
        assertEquals(listOf(pen.serial to "novorapid"), registry.insulinChanges)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rejectsAHiddenOrUnknownInsulinWithoutWriting() = runTest {
        val useCase = ChangePenInsulinUseCase(registry, catalog, clock, logger)

        assertEquals(ChangePenInsulinResult.InsulinNotAvailable, useCase(pen.serial, "old", traceId))
        assertEquals(ChangePenInsulinResult.InsulinNotAvailable, useCase(pen.serial, "missing", traceId))
        assertTrue(registry.insulinChanges.isEmpty())
    }

    @Test
    fun changeInsulinLogsOneRedactedErrorWhenStorageFails() = runTest {
        registry.failure = IllegalStateException("write SERIAL-1234 failed")

        assertFailsWith<DomainError.Storage> {
            ChangePenInsulinUseCase(registry, catalog, clock, logger)(pen.serial, "novorapid", traceId)
        }

        val record = logger.records.single()
        assertEquals("diary.setting_write_failed", record.eventCode.value)
        assertFalse(record.toString().contains("SERIAL-1234"))
    }

    @Test
    fun forgetHidesThePenAndTouchesNothingElse() = runTest {
        ForgetPenUseCase(registry, clock, logger)(pen.serial, traceId)

        assertEquals(listOf(pen.serial), registry.forgottenSerials)
        assertTrue(ObservePensUseCase(registry)().first().isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun forgetLogsOneRedactedErrorWhenStorageFails() = runTest {
        val cause = IllegalStateException("forget SERIAL-1234 failed")
        registry.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            ForgetPenUseCase(registry, clock, logger)(pen.serial, traceId)
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals("diary.setting_write_failed", record.eventCode.value)
        assertFalse(record.toString().contains("SERIAL-1234"))
    }

    @Test
    fun forgetRethrowsCancellationUnlogged() = runTest {
        val cancellation = CancellationException("cancelled")
        registry.failure = cancellation

        val thrown = assertFailsWith<CancellationException> {
            ForgetPenUseCase(registry, clock, logger)(pen.serial, traceId)
        }

        assertSame(cancellation, thrown)
        assertTrue(logger.records.isEmpty())
    }
}
