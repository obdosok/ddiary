package com.ddiary.ui.screen.composer

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.DeleteRecordUseCase
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.InsulinRepository
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.MealRepository
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.RestoreRecordUseCase
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.diary.UndoSaveUseCase
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.time.LocalDateTimeConverter

/**
 * Collaborators of the composer sheet, grouped so every port is still built by the composition
 * root (docs/specs/0006-ui-core.md, ADR 0007).
 */
data class ComposerDependencies(
    val glucoseEntryService: GlucoseEntryService,
    val insulinEntryService: InsulinEntryService,
    val mealEntryService: MealEntryService,
    val activity: ComposerActivityPorts,
    val favourites: FavouritesUseCase,
    val suggestMeals: SuggestMealsUseCase,
    val repeatMeal: RepeatMealUseCase,
    val quickMeals: SuggestQuickMealsUseCase,
    val observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    val observeInjectionSites: ObserveInjectionSitesUseCase,
    val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
    val glucoseRepository: GlucoseRepository,
    val insulinRepository: InsulinRepository,
    val mealRepository: MealRepository,
    val deleteRecord: DeleteRecordUseCase,
    val restoreRecord: RestoreRecordUseCase,
    val undoSave: UndoSaveUseCase,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val clock: Clock,
    val localDateTimeConverter: LocalDateTimeConverter,
    val mealAi: MealAiSupport? = null,
    val mealPhotos: MealPhotoSupport? = null,
    val mealBarcode: MealBarcodeSupport? = null,
)
