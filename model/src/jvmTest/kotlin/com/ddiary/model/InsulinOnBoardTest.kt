package com.ddiary.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class InsulinOnBoardTest {
    private val curve = ExponentialInsulinCurve(105.0, 360.0, 0.0)
    private val minute = 60_000L
    private val now = 1_000_000_000L

    private fun iob(doses: List<BolusDose>) = InsulinOnBoard.at(now, doses) { curve }

    @Test
    fun emptyListGivesZero() {
        assertEquals(0.0, iob(emptyList()), 0.0)
    }

    @Test
    fun singleDoseIsUnitsTimesRemaining() {
        val dose = BolusDose(now - 120 * minute, 4.0, "humalog")
        assertEquals(4.0 * curve.remaining(120.0), iob(listOf(dose)), 1e-9)
    }

    @Test
    fun twoDosesSumEachContribution() {
        val a = BolusDose(now - 60 * minute, 2.0, "humalog")
        val b = BolusDose(now - 200 * minute, 3.5, "humalog")
        assertEquals(iob(listOf(a)) + iob(listOf(b)), iob(listOf(a, b)), 1e-9)
    }

    @Test
    fun futureDoseCountsFully() {
        assertEquals(2.5, iob(listOf(BolusDose(now + 30 * minute, 2.5, "humalog"))), 1e-9)
    }

    @Test
    fun doseAtEvaluationTimeCountsFully() {
        assertEquals(2.0, iob(listOf(BolusDose(now, 2.0, "humalog"))), 1e-9)
    }

    @Test
    fun expiredDoseCountsZero() {
        assertEquals(0.0, iob(listOf(BolusDose(now - 400 * minute, 5.0, "humalog"))), 1e-9)
    }

    @Test
    fun curveIsChosenPerInsulinId() {
        val fast = ExponentialInsulinCurve(60.0, 240.0, 0.0)
        val doses = listOf(BolusDose(now - 200 * minute, 1.0, "fast"), BolusDose(now - 200 * minute, 1.0, "slow"))
        val total = InsulinOnBoard.at(now, doses) { id -> if (id == "fast") fast else curve }
        assertEquals(fast.remaining(200.0) + curve.remaining(200.0), total, 1e-9)
    }

    @Test
    fun rejectsInvalidDoses() {
        assertFailsWith<IllegalArgumentException> { BolusDose(now, -0.1, "humalog") }
        assertFailsWith<IllegalArgumentException> { BolusDose(now, Double.NaN, "humalog") }
        assertFailsWith<IllegalArgumentException> { BolusDose(now, Double.POSITIVE_INFINITY, "humalog") }
        assertFailsWith<IllegalArgumentException> { BolusDose(now, 1.0, " ") }
    }

    @Test
    fun zeroUnitsIsAccepted() {
        assertEquals(0.0, iob(listOf(BolusDose(now, 0.0, "humalog"))), 0.0)
    }
}
