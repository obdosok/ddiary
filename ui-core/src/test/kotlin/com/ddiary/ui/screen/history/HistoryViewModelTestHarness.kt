package com.ddiary.ui.screen.history

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.diary.ObserveHistoryUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.GramsFormatter
import com.ddiary.ui.format.HistoryDateFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

internal fun historyEpochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
    LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

internal data class HistoryFakes(
    val glucose: HistoryFakeGlucoseRepository = HistoryFakeGlucoseRepository(),
    val insulin: HistoryFakeInsulinRepository = HistoryFakeInsulinRepository(),
    val meal: HistoryFakeMealRepository = HistoryFakeMealRepository(),
    val activity: HistoryFakeActivityRepository = HistoryFakeActivityRepository(),
    val catalog: HistoryFakeCatalogRepository = HistoryFakeCatalogRepository(),
    val sites: HistoryFakeSiteRepository = HistoryFakeSiteRepository(),
)

internal data class HistoryRenderOptions(
    val locale: Locale = Locale.ENGLISH,
    val displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    val subtitleSeparator: String = " · ",
)

internal fun createHistoryViewModel(
    fakes: HistoryFakes = HistoryFakes(),
    clock: FakeClock = FakeClock(epochMs = historyEpochMs(2026, 12, 14, 15, 0)),
    logger: FakeLogger = FakeLogger(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
    render: HistoryRenderOptions = HistoryRenderOptions(),
): HistoryViewModel = HistoryViewModel(
    observeHistory = ObserveHistoryUseCase(fakes.glucose, fakes.insulin, fakes.meal, fakes.activity, clock),
    observations = HistoryObservations(
        insulinCatalog = ObserveInsulinCatalogUseCase(fakes.catalog),
        injectionSites = ObserveInjectionSitesUseCase(fakes.sites),
    ),
    idGenerator = idGenerator,
    logger = logger,
    clock = clock,
    display = historyDisplay(render.locale, render.displayUnit, render.subtitleSeparator),
)

internal fun historyDisplay(
    locale: Locale = Locale.ENGLISH,
    displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    subtitleSeparator: String = " · ",
): HistoryDisplay = HistoryDisplay(
    glucose = ManualGlucoseDisplay(
        unit = displayUnit,
        formatter = GlucoseFormatter(locale, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
    ),
    insulinFormatter = InsulinDoseFormatter(locale),
    insulinUnitTemplate = "%1\$s U",
    rowBolusTemplate = "%1\$s bolus",
    rowBasalTemplate = "%1\$s basal",
    siteNotSet = "site not set",
    siteSideTemplate = "%1\$s, %2\$s",
    siteAbdomen = "Abdomen",
    siteArm = "Arm",
    siteThigh = "Thigh",
    sideLeft = "left",
    sideRight = "right",
    sourceNfc = "NFC pen",
    sourceCompanion = "Companion",
    airShot = "air shot",
    fingerstick = "Fingerstick",
    subtitleSeparator = subtitleSeparator,
    searchTypeBolus = "bolus",
    searchTypeBasal = "basal",
    searchTypeInsulin = "insulin",
    searchTypeGlucose = "glucose",
    searchTypeFingerstick = "fingerstick",
    searchTypeMeal = "meal",
    rowMealCarbsTemplate = "%1\$s g carbs",
    rowCarbsNotSet = "Carbs not set",
    rowMealFactorTemplate = "×%1\$s",
    rowMealKcalTemplate = "%1\$s kcal",
    gramsFormatter = GramsFormatter(locale),
    dayFormatter = HistoryDateFormatter(locale),
    activity = HistoryActivityDisplay(
        types = ActivityType.entries.associateWith { it.code.replaceFirstChar(Char::uppercase) },
        intensities = mapOf(
            ActivityIntensity.LIGHT to "Light",
            ActivityIntensity.MODERATE to "Moderate",
            ActivityIntensity.VIGOROUS to "Vigorous",
        ),
        durationTemplate = "%1\$d min",
        rowRangeTemplate = "%1\$s–%2\$s",
        detailRangeTemplate = "%1\$s to %2\$s",
        detailIntensityTemplate = "Intensity: %1\$s",
        detailSourceTemplate = "Source: %1\$s",
        sourceManual = "Manual",
        sourceHealthConnect = "Health Connect",
    ),
)

internal fun historyGlucose(
    id: String,
    utcEpochMs: Long,
    mgDl: Double = 124.0,
    status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    source: SourceId = SourceId.MANUAL,
): GlucoseReading = GlucoseReading(
    id = id,
    value = GlucoseValue.fromMgDl(mgDl),
    status = status,
    eventTime = EventTime(utcEpochMs, 0),
    source = source,
    externalId = null,
    updatedAtMs = utcEpochMs,
)

internal fun historyInsulin(
    id: String,
    utcEpochMs: Long,
    doseUnits: Double = 4.0,
    insulinId: String = "fiasp",
    category: InsulinCategory = InsulinCategory.BOLUS,
): InsulinRecord = InsulinRecord(
    id = id,
    insulinId = insulinId,
    category = category,
    dose = InsulinUnits(doseUnits),
    eventTime = EventTime(utcEpochMs, 0),
    injectionSite = null,
    injectionSide = null,
    isAirShot = false,
    source = SourceId.MANUAL,
    externalId = null,
    updatedAtMs = utcEpochMs,
)

internal fun historyMeal(
    id: String,
    utcEpochMs: Long,
    text: String = "beet soup",
    carbsGrams: Double? = 41.0,
    source: SourceId = SourceId.LOCAL_COMPANION,
): MealReading = MealReading(
    id = id,
    meal = MealRecord(
        text = text,
        components = emptyList(),
        reportedCarbsGrams = carbsGrams,
        source = source,
    ),
    eventTime = EventTime(utcEpochMs, 0),
    externalId = "ext-$id",
    updatedAtMs = utcEpochMs,
    sourceRevision = 1L,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun runHistoryTest(block: suspend TestScope.() -> Unit) = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
        block()
    } finally {
        Dispatchers.resetMain()
    }
}

internal fun historyActivity(
    id: String,
    utcEpochMs: Long,
    type: ActivityType = ActivityType.RUNNING,
    intensity: ActivityIntensity? = null,
    source: SourceId = SourceId.MANUAL,
): ActivitySession = ActivitySession(
    id = id,
    start = EventTime(utcEpochMs, 0),
    endUtcMs = utcEpochMs + 30 * 60_000L,
    type = type,
    intensity = intensity,
    note = null,
    source = source,
    externalId = if (source == SourceId.MANUAL) null else "ext-$id",
)
