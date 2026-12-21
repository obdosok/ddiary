package com.ddiary.model

import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DefaultInsulinCurvesTest {
    private val ultraRapid = ExponentialInsulinCurve(55.0, 300.0, 0.0)
    private val rapid = ExponentialInsulinCurve(75.0, 300.0, 0.0)

    private fun assertSameCurve(expected: ExponentialInsulinCurve, actual: InsulinActionCurve) {
        assertEquals(expected.version, actual.version)
        for (t in listOf(0.0, 30.0, 55.0, 75.0, 180.0, 299.0, 300.0)) {
            assertEquals(expected.activity(t), actual.activity(t), 1e-12)
            assertEquals(expected.remaining(t), actual.remaining(t), 1e-12)
        }
    }

    @Test
    fun ultraRapidDefaultsMatchSpecValues() {
        val curve = DefaultInsulinCurves.forCatalogId("fiasp", InsulinCategory.BOLUS)
        assertEquals(0.09, curve.remaining(180.0), 0.01)
        assertEquals(0.18, 1 - curve.remaining(40.0), 0.01)
        assertEquals(0.0, curve.remaining(300.0), 1e-12)
    }

    @Test
    fun rapidDefaultsMatchSpecValues() {
        val curve = DefaultInsulinCurves.forCatalogId("novorapid", InsulinCategory.BOLUS)
        assertEquals(0.16, curve.remaining(180.0), 0.01)
        assertEquals(0.12, 1 - curve.remaining(40.0), 0.01)
        assertEquals(0.0, curve.remaining(300.0), 1e-12)
    }

    @Test
    fun ultraRapidCatalogIds() {
        for (id in listOf("fiasp", "lyumjev")) {
            assertSameCurve(ultraRapid, DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS))
        }
    }

    @Test
    fun rapidCatalogIds() {
        for (id in listOf("novorapid", "humalog", "apidra")) {
            assertSameCurve(rapid, DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS))
        }
    }

    @Test
    fun unknownBolusInsulinGetsRapidFallback() {
        assertSameCurve(rapid, DefaultInsulinCurves.forCatalogId("custom-1", InsulinCategory.BOLUS))
    }

    @Test
    fun basalInsulinHasNoActionCurve() {
        assertFailsWith<IllegalArgumentException> {
            DefaultInsulinCurves.forCatalogId("lantus", InsulinCategory.BASAL)
        }
    }
}
