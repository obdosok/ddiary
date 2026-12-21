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

    private fun localDose(day: Int, hour: Int, minute: Int, units: Double, offsetSeconds: Int) =
        InsulinDose((day * 86_400L + hour * 3_600L + minute * 60L - offsetSeconds) * 1_000L, units, false)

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
        // UTC: day 99 is complete and has insulin, so 4 days total 91 U: mean 22.75 U.
        assertEquals(1960.0 / 22.75, assertNotNull(isf(base + lateUtc, 0)).value, 1e-9)
        // At +2 h it falls on day 100, the evaluation day, and is ignored: 3 days, mean 7 U.
        assertEquals(1960.0 / 7.0, assertNotNull(isf(base + lateUtc, 7_200)).value, 1e-9)
    }

    @Test
    fun isfUsesMeanOverCompleteDaysWithInsulinNotSevenDays() {
        val doses = listOf(96, 97, 98).map { dose(it, 30.0) }
        assertEquals(1960.0 / 30.0, assertNotNull(isf(doses)).value, 1e-9)
    }

    @Test
    fun airShotOnlyDayIsNotADayWithInsulin() {
        assertNull(isf(listOf(dose(99, 10.0), dose(98, 10.0), dose(97, 50.0, air = true))))
        val doses = listOf(dose(99, 10.0), dose(98, 10.0), dose(97, 10.0), dose(96, 60.0, air = true))
        assertEquals(1960.0 / 10.0, assertNotNull(isf(doses)).value, 1e-9)
    }

    @Test
    fun dosesAroundLocalMidnightFallOnTheirLocalDaysForPositiveAndNegativeOffsets() {
        for (offset in listOf(3_600, -3_600)) {
            val base = (93..95).map { dose(it, 10.0) }
            // Local 23:30 on day 96 and local 00:30 on day 97: two days, 5 days of 10 U in total.
            val beforeMidnight = localDose(96, 23, 30, 10.0, offset)
            val afterMidnight = localDose(97, 0, 30, 10.0, offset)
            val value = assertNotNull(isf(base + beforeMidnight + afterMidnight, offset))
            assertEquals(1960.0 / 10.0, value.value, 1e-9, "offset $offset")
        }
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
