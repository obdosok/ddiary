package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

class SpokenSignTest {
    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun positiveDeltaIsPlus() {
        assertEquals(SpokenSign.PLUS, signOf(4.0))
    }

    @Test
    fun negativeDeltaIsMinus() {
        assertEquals(SpokenSign.MINUS, signOf(-12.0))
    }

    @Test
    fun deltaThatRoundsToZeroHasNoSign() {
        assertEquals(SpokenSign.NONE, signOf(0.04))
    }

    private fun signOf(deltaMgDl: Double): SpokenSign = spokenSign(
        signedDeltaText = formatter.formatDelta(deltaMgDl, DisplayUnit.MG_DL),
        deltaMagnitudeText = formatter.formatDelta(abs(deltaMgDl), DisplayUnit.MG_DL),
        deltaMgDl = deltaMgDl,
    )
}
