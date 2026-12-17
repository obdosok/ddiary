package com.ddiary.ui.screen.home

import com.ddiary.common.LocalOffsetResolver
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.BasalScheduleRepository
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.GramsFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal fun homeCatalogEntries(): List<InsulinCatalogEntry> = listOf(
    InsulinCatalogEntry(
        id = "fiasp",
        name = "Fiasp",
        category = InsulinCategory.BOLUS,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = true,
    ),
    InsulinCatalogEntry(
        id = "tresiba",
        name = "Tresiba",
        category = InsulinCategory.BASAL,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = true,
    ),
)

internal class FakeBasalScheduleRepository(
    initial: BasalSchedule? = null,
) : BasalScheduleRepository {
    private val schedule = MutableStateFlow(initial)

    override fun observeSchedule(): Flow<BasalSchedule?> = schedule

    override suspend fun save(schedule: BasalSchedule?) {
        this.schedule.value = schedule
    }

    fun emit(schedule: BasalSchedule?) {
        this.schedule.value = schedule
    }
}

internal object FixedOffsetResolver : LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int = 0
}

internal fun homeDisplay(
    locale: Locale = Locale.ENGLISH,
    unit: DisplayUnit = DisplayUnit.MG_DL,
): HomeDisplay = HomeDisplay(
    glucose = ManualGlucoseDisplay(
        unit = unit,
        formatter = GlucoseFormatter(locale, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
    ),
    insulinFormatter = InsulinDoseFormatter(locale),
    insulinUnitLabel = "U",
    insulinUnitTemplate = "%1\$s U",
    basalCardTitleTemplate = "Basal at %1\$s",
    basalCardDueInTemplate = "%1\$s · %2\$s as scheduled · in %3\$s",
    basalCardOverdueTemplate = "%1\$s · %2\$s as scheduled · %3\$s ago",
    ageMinutesTemplate = "%1\$d min",
    ageHoursTemplate = "%1\$d h",
    ageHoursMinutesTemplate = "%1\$d h %2\$d min",
    rowMealCarbsTemplate = "%1\$s g carbs",
    rowCarbsNotSet = "Carbs not set",
    sourceCompanion = "Companion",
    subtitleSeparator = " · ",
    gramsFormatter = GramsFormatter(locale),
)
