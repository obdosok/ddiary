package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.ddiary.diary.DeleteRecordUseCase
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.RestoreRecordUseCase
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.diary.UndoSaveUseCase
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import org.robolectric.shadows.ShadowDialog

internal fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
    LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

internal fun createComposerViewModel(
    clock: FakeClock = FakeClock(epochMs(2026, 12, 14, 12, 30)),
    repository: FakeGlucoseRepository = FakeGlucoseRepository(),
    insulin: InsulinFakes = InsulinFakes(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
    logger: FakeLogger = FakeLogger(),
): ComposerViewModel {
    val converter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)
    val mealRepository = insulin.meal
    val deleteRecord = DeleteRecordUseCase(repository, insulin.repository, mealRepository, clock, logger)
    return ComposerViewModel(
        dependencies = ComposerDependencies(
            glucoseEntryService = GlucoseEntryService(repository, clock, idGenerator, logger),
            insulinEntryService = InsulinEntryService(
                repository = insulin.repository,
                catalogRepository = insulin.catalog,
                resolveDefaultInsulin = ResolveDefaultInsulinUseCase(insulin.catalog, insulin.repository),
                clock = clock,
                idGenerator = idGenerator,
                logger = logger,
            ),
            mealEntryService = MealEntryService(mealRepository, clock, idGenerator, logger),
            activity = activityPorts(insulin.activity, clock, idGenerator, logger),
            favourites = FavouritesUseCase(insulin.favourites, mealRepository, clock, idGenerator, logger),
            suggestMeals = SuggestMealsUseCase(mealRepository, insulin.foodDefaults, Dispatchers.Unconfined) { "en" },
            repeatMeal = RepeatMealUseCase(clock),
            quickMeals = SuggestQuickMealsUseCase(insulin.favourites, mealRepository, clock),
            observeInsulinCatalog = ObserveInsulinCatalogUseCase(insulin.catalog),
            observeInjectionSites = ObserveInjectionSitesUseCase(insulin.sites),
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(insulin.catalog, insulin.repository),
            glucoseRepository = repository,
            insulinRepository = insulin.repository,
            mealRepository = mealRepository,
            deleteRecord = deleteRecord,
            restoreRecord = RestoreRecordUseCase(repository, insulin.repository, mealRepository, clock, logger),
            undoSave = UndoSaveUseCase(deleteRecord, repository, insulin.repository, mealRepository, clock, logger),
            idGenerator = idGenerator,
            logger = logger,
            clock = clock,
            localDateTimeConverter = converter,
            mealAi = insulin.mealAi,
            mealPhotos = insulin.mealPhotos,
            mealBarcode = insulin.mealBarcode,
        ),
        time = ManualGlucoseTime(clock, converter),
        display = ManualGlucoseDisplay(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        ),
        insulinFormatter = InsulinDoseFormatter(Locale.US),
        mealFormatter = MealNumberFormatter(Locale.US),
    )
}

/** A new meal form with one component, the state after a first pick (UI spec 0003 section 2a). */
internal fun ComposerViewModel.withOneComponent(name: String = "Oats"): ComposerViewModel {
    mealForm.onComponentAdded(name)
    mealForm.onComponentCollapsed()
    return this
}

internal fun ComposeContentTestRule.showComposerSheet(
    viewModel: ComposerViewModel = createComposerViewModel().apply { onOpened() },
): ComposerViewModel {
    setContent {
        DdiaryTheme(darkTheme = false) {
            composerSheet(viewModel)
        }
    }
    waitForIdle()
    // The default insulin is a storage read; assert against the settled chip, not the loading "…".
    waitUntil(SETTLE_TIMEOUT_MS) {
        val insulin = viewModel.state.value.insulin
        insulin.insulinId != null || insulin.insulinsOfCategory.isEmpty()
    }
    waitForIdle()
    return viewModel
}

/** Dismisses the newest dialog the way the Android back gesture does. */
internal fun ComposeContentTestRule.backOnTheLatestDialog() {
    val dialog = requireNotNull(ShadowDialog.getLatestDialog()) { "no dialog is shown" }
    dialog.onBackPressed()
    waitForIdle()
}

private const val SETTLE_TIMEOUT_MS = 5_000L

internal fun ComposeContentTestRule.selectMealTab() {
    onNodeWithText("Meal").performClick()
    waitForIdle()
}

internal fun ComposeContentTestRule.selectInsulinTab() {
    onNodeWithText("Insulin").performClick()
    waitForIdle()
}

internal fun ComposeContentTestRule.selectGlucoseTab() {
    onNodeWithText("Glucose").performClick()
    waitForIdle()
}

internal fun ComposeContentTestRule.enterGlucoseValue(value: String) {
    selectGlucoseTab()
    onNode(hasSetTextAction()).performTextInput(value)
    waitForIdle()
}

internal fun ComposeContentTestRule.enterInsulinDose(value: String) {
    onNode(hasSetTextAction()).performTextInput(value)
    waitForIdle()
}

/** Opens the inline search: "Add more" on a form with a component, else the field of the empty form. */
internal fun ComposeContentTestRule.openMealSearch() {
    val addMore = hasText("Add more") and !hasSetTextAction()
    val entry = if (onAllNodes(addMore).fetchSemanticsNodes().isEmpty()) hasSetTextAction() else addMore
    onNode(entry).performScrollTo().performClick()
    waitForIdle()
}

/** A node with this text outside the meal name row, which shows the same automatic name (T10.86). */
internal fun ComposeContentTestRule.onComponentRow(name: String) =
    onNode(hasText(name) and !hasContentDescription("Edit the meal name"))

/** A tap on "Refine with AI" turns the row into its input (UI spec 0003 section 2a). */
internal fun ComposeContentTestRule.openRefine() {
    onNodeWithText("Refine with AI").performScrollTo().performClick()
    waitForIdle()
}
