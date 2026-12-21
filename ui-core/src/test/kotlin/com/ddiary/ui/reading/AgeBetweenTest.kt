package com.ddiary.ui.reading

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class AgeBetweenTest {
    private val display = ReadingSummaryDisplay(
        glucose = ManualGlucoseDisplay(DisplayUnit.MG_DL, GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))),
        ageMinutesTemplate = "%1\$d min",
        ageHoursTemplate = "%1\$d h",
        ageHoursMinutesTemplate = "%1\$d h %2\$d min",
    )

    @Test
    fun minutesHoursAndBothUseTheHeaderTemplates() {
        assertEquals("35 min", ageTextBetween(0, 35 * MINUTE, display))
        assertEquals("2 h", ageTextBetween(0, 120 * MINUTE, display))
        assertEquals("1 h 5 min", ageTextBetween(0, 65 * MINUTE, display))
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
