package com.ddiary.model

import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DefaultInsulinCurvesTest {
    private val ultraRapid = ExponentialInsulinCurve(90.0, 360.0, 0.0)
    private val rapid = ExponentialInsulinCurve(105.0, 360.0, 0.0)

    private fun assertSameCurve(expected: ExponentialInsulinCurve, actual: InsulinActionCurve) {
        assertEquals(expected.version, actual.version)
        for (t in listOf(0.0, 30.0, 90.0, 105.0, 180.0, 300.0, 359.0)) {
            assertEquals(expected.activity(t), actual.activity(t), 1e-12)
            assertEquals(expected.remaining(t), actual.remaining(t), 1e-12)
        }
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
