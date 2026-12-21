package com.ddiary.forecast

import com.ddiary.model.ModelVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val MULTIPLIER = 1.2816

class BandTableTest {
    private val table = BandTable(
        ModelVersion("band-test", 1),
        listOf(BandAnchor(0, 0.0, 0.0), BandAnchor(30, -10.0, 20.0), BandAnchor(60, -30.0, 40.0)),
    )

    @Test
    fun interpolatesLinearlyBetweenAnchors() {
        val errors = table.errorsAt(15.0)
        assertEquals(-5.0, errors.lowError, 1e-9)
        assertEquals(10.0, errors.highError, 1e-9)
        assertEquals(-20.0, table.errorsAt(45.0).lowError, 1e-9)
    }

    @Test
    fun extrapolatesWithTheSlopeOfTheLastSegment() {
        val errors = table.errorsAt(90.0)
        assertEquals(-50.0, errors.lowError, 1e-9)
        assertEquals(60.0, errors.highError, 1e-9)
    }

    @Test
    fun singleAnchorTableIsConstant() {
        val single = BandTable(ModelVersion("band-test", 1), listOf(BandAnchor(0, -3.0, 4.0)))
        assertEquals(BandErrors(-3.0, 4.0), single.errorsAt(100.0))
    }

    @Test
    fun populationTableHasTheDocumentedErrors() {
        val population = BandTable.population
        assertEquals(ModelVersion("band-population", 1), population.version)
        assertEquals(BandErrors(0.0, 0.0), population.errorsAt(0.0))
        assertEquals(20.0 * MULTIPLIER, population.errorsAt(30.0).highError, 1e-9)
        assertEquals(-32.0 * MULTIPLIER, population.errorsAt(60.0).lowError, 1e-9)
        assertEquals(46.0 * MULTIPLIER, population.errorsAt(120.0).highError, 1e-9)
        assertTrue(population.errorsAt(240.0).highError > population.errorsAt(120.0).highError)
    }

    @Test
    fun rejectsInvalidTables() {
        val version = ModelVersion("band-test", 1)
        assertFailsWith<IllegalArgumentException> { BandTable(version, emptyList()) }
        assertFailsWith<IllegalArgumentException> { BandTable(version, listOf(BandAnchor(5, -1.0, 1.0))) }
        assertFailsWith<IllegalArgumentException> {
            BandTable(version, listOf(BandAnchor(0, 0.0, 0.0), BandAnchor(0, -1.0, 1.0)))
        }
        assertFailsWith<IllegalArgumentException> { BandAnchor(10, 1.0, 2.0) }
        assertFailsWith<IllegalArgumentException> { BandAnchor(10, -2.0, -1.0) }
    }
}
