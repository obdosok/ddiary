package com.ddiary.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ModelParametersTest {
    private val dayMs = 86_400_000L
    private val eval = 100 * dayMs + 3_600_000L

    private fun dose(day: Int, units: Double, air: Boolean = false, offsetMs: Long = 43_200_000L) =
        InsulinDose(day * dayMs + offsetMs, units, air)

    private fun isf(doses: List<InsulinDose>, offset: Int = 0) =
        IsfDefaults.fromTotalDailyDose(doses, eval, offset)

    private fun sevenDays() = (93..99).flatMap { listOf(dose(it, 10.0), dose(it, 20.0)) }

    @Test
    fun isfIs1960OverTddForSevenDaysExcludingAirShots() {
        val value = assertNotNull(isf(sevenDays() + dose(95, 50.0, air = true)))
        assertEquals(1960.0 / 30.0, value.value, 1e-9)
        assertEquals(ParameterOrigin.DEFAULT, value.origin)
        assertEquals(ModelVersion("isf-default-tdd", 1), value.version)
    }

    @Test
    fun isfUndefinedBelowThreeDaysWithInsulin() {
        assertNull(isf(listOf(dose(99, 10.0), dose(98, 10.0))))
        assertNull(isf(listOf(dose(99, 10.0), dose(99, 5.0), dose(98, 10.0), dose(97, 10.0, air = true))))
        assertNotNull(isf(listOf(dose(99, 10.0), dose(98, 10.0), dose(97, 10.0))))
    }

    @Test
    fun isfUndefinedWhenTddIsZero() {
        assertNull(isf((95..99).map { dose(it, 0.0) }))
    }

    @Test
    fun isfIgnoresPartialEvaluationDayAndDaysOlderThanSeven() {
        val old = dose(92, 1000.0)
        val today = dose(100, 1000.0, offsetMs = 1_000L)
        val value = assertNotNull(isf(sevenDays() + old + today))
        assertEquals(1960.0 / 30.0, value.value, 1e-9)
    }

    @Test
    fun isfUsesLocalCalendarDaysFromUtcOffset() {
        val lateUtc = dose(99, 70.0, offsetMs = 23L * 3_600_000L)
        val base = (96..98).map { dose(it, 7.0) }
        // UTC: day 99 is complete; at +2 h it falls on day 100, the evaluation day, and is ignored.
        assertEquals(1960.0 / 13.0, assertNotNull(isf(base + lateUtc, 0)).value, 1e-9)
        assertEquals(1960.0 / 3.0, assertNotNull(isf(base + lateUtc, 7_200)).value, 1e-9)
    }

    @Test
    fun isfRejectsNegativeUnits() {
        assertFailsWith<IllegalArgumentException> { InsulinDose(0L, -1.0, false) }
    }

    @Test
    fun carbFactorIs274OverWeight() {
        val value = assertNotNull(CarbFactorDefaults.fromBodyWeight(70.0))
        assertEquals(274.0 / 70.0, value.value, 1e-9)
        assertEquals(ParameterOrigin.DEFAULT, value.origin)
        assertEquals(ModelVersion("carb-factor-default-weight", 1), value.version)
        assertNotNull(CarbFactorDefaults.fromBodyWeight(20.0))
        assertNotNull(CarbFactorDefaults.fromBodyWeight(300.0))
    }

    @Test
    fun carbFactorUndefinedWithoutWeightAndRejectsOutOfRange() {
        assertNull(CarbFactorDefaults.fromBodyWeight(null))
        assertFailsWith<IllegalArgumentException> { CarbFactorDefaults.fromBodyWeight(19.9) }
        assertFailsWith<IllegalArgumentException> { CarbFactorDefaults.fromBodyWeight(300.1) }
        assertFailsWith<IllegalArgumentException> { CarbFactorDefaults.fromBodyWeight(Double.NaN) }
    }

    @Test
    fun manualValuesWinWithManualOriginAndVersion() {
        val defaults = ModelParameterSet(isf(sevenDays()), CarbFactorDefaults.fromBodyWeight(70.0))
        val set = ModelParameters.resolve(ManualParameters(isf = 45.0, carbFactor = 5.0), defaults)
        assertEquals(ParameterValue(45.0, ParameterOrigin.MANUAL, ModelVersion("manual", 1)), set.isf)
        assertEquals(ParameterValue(5.0, ParameterOrigin.MANUAL, ModelVersion("manual", 1)), set.carbFactor)
    }

    @Test
    fun defaultsAreKeptWhenNoManualValueAndNullWhenNeitherExists() {
        val defaults = ModelParameterSet(isf(sevenDays()), null)
        val set = ModelParameters.resolve(ManualParameters(null, null), defaults)
        assertEquals(defaults, set)
        val empty = ModelParameterSet(null, null)
        assertEquals(empty, ModelParameters.resolve(ManualParameters(null, null), empty))
        val manualOnly = ModelParameters.resolve(ManualParameters(null, 4.0), ModelParameterSet(null, null))
        assertNull(manualOnly.isf)
        assertEquals(ParameterOrigin.MANUAL, manualOnly.carbFactor?.origin)
    }

    @Test
    fun manualValuesMustBePositive() {
        assertFailsWith<IllegalArgumentException> { ManualParameters(0.0, null) }
        assertFailsWith<IllegalArgumentException> { ManualParameters(null, -1.0) }
        assertFailsWith<IllegalArgumentException> { ManualParameters(Double.NaN, null) }
    }
}
