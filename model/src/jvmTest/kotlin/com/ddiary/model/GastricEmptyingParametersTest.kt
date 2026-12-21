package com.ddiary.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GastricEmptyingParametersTest {
    private val prior = ModelVersion("meal-absorption", 3)
    private val manual = ModelVersion("manual", 1)

    @Test
    fun defaultsAreThePriorsWithDefaultOriginAndTheMealAbsorptionVersion() {
        val set = ModelParameters.resolve(ManualParameters(null, null), ModelParameterSet(null, null))

        assertEquals(ParameterValue(120.0, ParameterOrigin.DEFAULT, prior), set.gastricEmptying.poolKcalPerHour)
        assertEquals(ParameterValue(180.0, ParameterOrigin.DEFAULT, prior), set.gastricEmptying.liquidKcalPerHour)
        assertEquals(ParameterValue(30.0, ParameterOrigin.DEFAULT, prior), set.gastricEmptying.lagMinutes)
        assertEquals(GastricEmptyingCoefficients.PRIORS, set.gastricEmptying.coefficients())
    }

    @Test
    fun eachManualValueWinsAloneWithManualOriginAndVersion() {
        val onlyPool = ModelParameters.resolve(
            ManualParameters(null, null, poolKcalPerHour = 150.0),
            ModelParameterSet(null, null),
        )
        assertEquals(ParameterValue(150.0, ParameterOrigin.MANUAL, manual), onlyPool.gastricEmptying.poolKcalPerHour)
        assertEquals(ParameterOrigin.DEFAULT, onlyPool.gastricEmptying.liquidKcalPerHour.origin)
        assertEquals(ParameterOrigin.DEFAULT, onlyPool.gastricEmptying.lagMinutes.origin)

        val all = ModelParameters.resolve(
            ManualParameters(null, null, poolKcalPerHour = 150.0, liquidKcalPerHour = 240.0, lagMinutes = 0.0),
            ModelParameterSet(null, null),
        )
        assertEquals(GastricEmptyingCoefficients(150.0, 240.0, 0.0), all.gastricEmptying.coefficients())
        assertEquals(ParameterValue(0.0, ParameterOrigin.MANUAL, manual), all.gastricEmptying.lagMinutes)
    }

    @Test
    fun manualEmptyingValuesMustBeValid() {
        assertFailsWith<IllegalArgumentException> { ManualParameters(null, null, poolKcalPerHour = 0.0) }
        assertFailsWith<IllegalArgumentException> { ManualParameters(null, null, liquidKcalPerHour = -1.0) }
        assertFailsWith<IllegalArgumentException> { ManualParameters(null, null, lagMinutes = -0.1) }
        assertFailsWith<IllegalArgumentException> { ManualParameters(null, null, lagMinutes = Double.NaN) }
    }
}
