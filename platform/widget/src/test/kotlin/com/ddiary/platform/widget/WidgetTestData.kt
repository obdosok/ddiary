package com.ddiary.platform.widget

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale

const val MINUTE = 60_000L
const val NOW = 1_800_000_000_000L

fun reading(
    ageMin: Long,
    mgDl: Double = 120.0,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    source: SourceId = SourceId.LOCAL_COMPANION,
): GlucoseReading = GlucoseReading(
    id = "r-$ageMin-$status-$source",
    value = GlucoseValue.fromMgDl(mgDl),
    status = status,
    eventTime = EventTime(NOW - ageMin * MINUTE, utcOffsetSeconds = 0),
    source = source,
    externalId = null,
    updatedAtMs = NOW,
)

fun display(unit: DisplayUnit = DisplayUnit.MG_DL) = ReadingSummaryDisplay(
    glucose = ManualGlucoseDisplay(unit, GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))),
    ageMinutesTemplate = "%1\$d min",
    ageHoursTemplate = "%1\$d h",
    ageHoursMinutesTemplate = "%1\$d h %2\$d min",
)
