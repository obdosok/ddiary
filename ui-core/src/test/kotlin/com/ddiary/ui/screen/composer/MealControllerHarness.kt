package com.ddiary.ui.screen.composer

import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.ObserveRecentMealsUseCase
import com.ddiary.diary.RecordType
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

internal class MealControllerHarness(
    val controller: MealFormController,
    val store: ComposerStateStore,
    val mealRepository: FakeMealRepository,
    val logger: FakeLogger,
    val clock: FakeClock,
    val favouriteRepository: FakeFavouriteRepository,
) {
    val meal: MealFormUiState get() = store.current().meal
}

internal fun mealDraft(): MealComponentDraft = MealComponentDraft(
    key = 1,
    nameText = "Bread",
    countText = "1",
    unit = NaturalUnit.SLICE,
    carbsText = "10",
    proteinText = "2",
    fatText = "1",
)

internal fun createMealHarness(
    scope: CoroutineScope,
    meal: MealFormUiState = MealFormUiState(),
    mealRepository: FakeMealRepository = FakeMealRepository(),
    favouriteRepository: FakeFavouriteRepository = FakeFavouriteRepository(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
): MealControllerHarness {
    val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
    val logger = FakeLogger()
    val foodDefaults = FakeFoodDefaults(listOf(libraryBread(), libraryRice()))
    val now = EventTime(clock.epochMs, utcOffsetSeconds = 0)
    val state = ComposerUiState(
        isOpen = true,
        editingRecordId = null,
        selectedTab = ComposerTab.INSULIN,
        time = TimeChipState(anchor = now, opening = now, selected = now),
        glucose = GlucoseFormUiState(
            valueText = "",
            validationError = null,
            isSaving = false,
            saveErrorVisible = false,
            pendingOutOfRange = null,
            displayUnit = DisplayUnit.MG_DL,
            rangeText = "",
        ),
        insulin = InsulinFormUiState(),
        discardDialogVisible = false,
        meal = meal,
    )
    val store = ComposerStateStore(state)
    val effects = Channel<ComposerUiEffect>(Channel.BUFFERED)
    val controller = MealFormController(
        store = store,
        environment = MealFormEnvironment(
            entryService = MealEntryService(mealRepository, clock, idGenerator, logger),
            favourites = FavouritesUseCase(favouriteRepository, mealRepository, clock, idGenerator, logger),
            suggestMeals = SuggestMealsUseCase(mealRepository, foodDefaults, Dispatchers.Unconfined) { "en" },
            recentMeals = ObserveRecentMealsUseCase(mealRepository),
            quickMeals = SuggestQuickMealsUseCase(favouriteRepository, mealRepository, clock),
            repeatMeal = RepeatMealUseCase(clock),
            idGenerator = idGenerator,
            logger = logger,
            time = clock,
            formatter = MealNumberFormatter(Locale.US),
            // Own job: an open favourites observation must not block runTest.
            scope = CoroutineScope(scope.coroutineContext + Job()),
            effectChannel = effects,
            onSaved = { _, _, _ -> },
        ),
    )
    return MealControllerHarness(
        controller = controller,
        store = store,
        mealRepository = mealRepository,
        logger = logger,
        clock = clock,
        favouriteRepository = favouriteRepository,
    )
}

internal fun ComposerViewModel.addSliceComponent(
    name: String = "Oats",
    count: String = "1",
    carbs: String = "30",
    protein: String = "5",
    fat: String = "3",
): Long {
    mealForm.onComponentAdded(name)
    val key = requireNotNull(state.value.meal.expandedKey)
    mealForm.onUnitSelected(key, "slice")
    mealForm.onComponentCountChanged(key, count)
    mealForm.onComponentCarbsChanged(key, carbs)
    mealForm.onComponentProteinChanged(key, protein)
    mealForm.onComponentFatChanged(key, fat)
    return key
}

internal fun runMealFormTest(block: suspend TestScope.() -> Unit) = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
        block()
    } finally {
        advanceUntilIdle()
        Dispatchers.resetMain()
    }
}
