package com.ddiary.diary

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FakePenRegistryTest {
    private fun pen(serial: String, insulinId: String = "novorapid", lastReadUtcMs: Long = 1_000) =
        RememberedPen(serial = serial, model = "NovoPen 6", insulinId = insulinId, lastReadUtcMs = lastReadUtcMs)

    @Test
    fun observesActivePensNewestReadFirstWithSerialTieBreak() = runTest {
        val registry = FakePenRegistry()

        registry.remember(pen("b-pen", lastReadUtcMs = 1_000))
        registry.remember(pen("a-pen", lastReadUtcMs = 1_000))
        registry.remember(pen("latest", lastReadUtcMs = 3_000))

        assertEquals(listOf("latest", "a-pen", "b-pen"), registry.observePens().first().map { it.serial })
    }

    @Test
    fun forgetHidesThePenAndRememberBringsItBackWithTheNewFields() = runTest {
        val registry = FakePenRegistry(listOf(pen("serial-1")))

        registry.forget("serial-1")

        assertNull(registry.find("serial-1"))
        assertEquals(emptyList(), registry.observePens().first())

        val relearned = pen("serial-1", insulinId = "fiasp", lastReadUtcMs = 4_000)
        registry.remember(relearned)

        assertEquals(relearned, registry.find("serial-1"))
        assertEquals(listOf(relearned), registry.observePens().first())
    }

    @Test
    fun changeInsulinAndMarkReadLeaveAForgottenPenForgotten() = runTest {
        val registry = FakePenRegistry(listOf(pen("serial-1")))
        registry.forget("serial-1")

        registry.changeInsulin("serial-1", "humalog")
        registry.markRead("serial-1", 9_000)

        assertNull(registry.find("serial-1"))
        assertEquals(emptyList(), registry.observePens().first())
    }

    @Test
    fun changeInsulinAndMarkReadUpdateAnActivePen() = runTest {
        val registry = FakePenRegistry(listOf(pen("serial-1")))

        registry.changeInsulin("serial-1", "humalog")
        registry.markRead("serial-1", 9_000)

        assertEquals(pen("serial-1", insulinId = "humalog", lastReadUtcMs = 9_000), registry.find("serial-1"))
        assertEquals(listOf("serial-1" to "humalog"), registry.insulinChanges)
        assertEquals(listOf("serial-1" to 9_000L), registry.markReads)
    }

    @Test
    fun everyOperationThrowsTheInjectedFailure() = runTest {
        val registry = FakePenRegistry(listOf(pen("serial-1")))
        val failure = IllegalStateException("disk full")
        registry.failure = failure

        assertFailsWith<IllegalStateException> { registry.find("serial-1") }
        assertFailsWith<IllegalStateException> { registry.remember(pen("serial-2")) }
        assertFailsWith<IllegalStateException> { registry.changeInsulin("serial-1", "humalog") }
        assertFailsWith<IllegalStateException> { registry.forget("serial-1") }
        assertFailsWith<IllegalStateException> { registry.markRead("serial-1", 9_000) }
    }
}
