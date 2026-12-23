# Module Spec: `:ui-core` — Shared Level A UI Foundation

- **Status:** Approved (2026-12-13)

Level A Android/Compose library (`com.ddiary.ui`) consumed by `:app-store` and `:app-full`. See [docs/spec.md Sections 5.1 & 8.3](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [docs/architecture.md Sections 2.2 & 6](../architecture.md#22-module-catalog-kmp-vs-android), [ADR 0004](../adr/0004-shared-level-a-ui-and-localization.md), [ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md), and [ADR 0008](../adr/0008-error-logging-foundation.md). Per-screen behavior and copy live in [docs/specs/ui/](ui/README.md).

## Why

- Put the Material 3 theme, accessibility baseline, `en`/`ru` string tables, locale resolution, unit formatting, and the unidirectional-data-flow (UDF) contract in one Level A module instead of duplicating them in `:app-store` and `:app-full` ([ADR 0004](../adr/0004-shared-level-a-ui-and-localization.md)).
- Keep every write behind `:diary`'s entry services and every saved or displayed glucose number behind `:core:domain`, so UI code cannot bypass the single write path or reimplement plausibility, rounding, or unit conversion ([ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)).
- Give `:app-full` pure Level A extension points for Level B/F chart overlays and headers without shipping or linking any Level B/F code in `:ui-core` or `:app-store`.

## Module Layout

| Package / path | Responsibility |
| :--- | :--- |
| `com.ddiary.ui.theme` | `DdiaryTheme`, Material 3 color/typography/shape tokens, spacing and touch-target dimensions. |
| `com.ddiary.ui.locale` | `AppLocale` resolution to a `Locale` for formatting; supported-language checks. |
| `com.ddiary.ui.format` | `DisplayUnit` glucose formatting, input parsing, plausible-range formatting, and `EventTime` display formatting. |
| `com.ddiary.ui.time` | `LocalDateTimeConverter` port and `DeviceZoneLocalDateTimeConverter` (java.time zone rules, fixed `ZoneId` in tests); built by T10.1. |
| `com.ddiary.ui.udf` | Base UDF contracts: immutable `UiState`, one-shot `UiEffect`, and the state-holder conventions. |
| `com.ddiary.ui.component` | Shared accessible composables and modifiers (labels, error text, minimum touch target, list row). |
| `com.ddiary.ui.screen.<screen>` | One package per screen: composable plus its `ViewModel`/state holder and screen-specific `UiState`/`UiEffect` types; `screen.home` holds Home, its reading header (`HomeHeaderReading` with fresh, stale, no-data, source, sync-result, and source-trend states), the `HomeChart`/`HomeChartCard` chart card with `chartScreenActions`/`rememberHomeChart`/`createChartDisplay`, and `HomeViewModel` (header, tiles, basal reminder); `screen.chart` holds `ChartUiState` (including `followingNow`, the nullable chip `span`, the chart events, and `navigation: ChartNavigationState` with loaded range, date-picker visibility, and fullscreen), `ChartViewModel` (`onPan`, `onZoom`, `onNow`, `onMinimapTap`, chips, and `onChartNavigation(ChartNavigationAction)` for date-picker visibility, day selection, focus time, and fullscreen), `ChartNavigationController` (jump to day, focus time, loaded-range and retry state), `ChartDayLoader` (older-day load of readings, doses, and meals through `ObserveChartWindowUseCase`), `ChartScreenActions`, `FullscreenChartScreen`, `ChartDependencies`, and `chartViewModelFactory`. |
| `com.ddiary.ui.shell` | Shared Level A shell building blocks: bottom bar items, placeholder screens, and the scaffold/inset layout (`shellScaffold`) used by each app's `AppShell`; each app owns its destination state and back handling. |
| `com.ddiary.ui.chart` | Pure chart logic and the Compose chart components: `ChartSpan` (3 h / 6 h / 24 h / 3 d, `matching`), `ChartLoadedRange` (inclusive-start, exclusive-end loaded range), `ChartViewport` (`endingAt`, `panBy`, `zoomBy`, `day`, `centredOn`, loaded-range clamping), `ChartPoint` mapping (with `id` and `isManual` for fingersticks), `ChartEvent`/`ChartEventLabels` mapping and localized marker templates, `ChartGeometry` (time/value pixels, display-unit Y ticks, span-specific X ticks and midnight lines via an injected UTC-offset function, non-manual source-channel strands with 15-minute gaps reaching 15 minutes past each viewport edge, `manualPoints` markers, `LO`/`HI` edge markers, nearest-point snap, dots rule), `ChartMarkers` (pure event marker layout: lanes, positions, labels within 24 h, collision thinning), `ChartMarkerPainter` (data-colour marker shapes and labels), `ChartRecordRef`/`ChartRecordKind` (record kind and id opened by a marker tap), `ChartMarkerTarget`/`ChartMarkerHitTest` (pure visible-marker targets and 48 dp hit testing for events, fingerstick diamonds, and edges, plus menu lines and tap actions), `ChartMarkerMenu` (small multi-marker menu), `ChartMarkerAccessibility` (one TalkBack node per visible marker with descriptions and the Edit action for insulin and fingersticks), `ChartCanvasState`/`ChartEmptyState`, `GlucoseChartCanvas` (drawing only, with the one-node TalkBack summary including event counts, Earlier/Later actions, empty states, pan/zoom, and tap gestures), `ChartNavigationCallbacks`, `ChartRangeBar` (range chips and 48 dp Now, Jump to date, and Fullscreen icon buttons), `ChartDatePicker` (Material date picker with future days disabled), `ChartMinimap` (loaded-days strip with the visible-window frame and tap mapping; after jumping to an older day, that day ±1 day), `ChartDisplay`, `ChartReadout` (touch-and-hold snapped readout listing events within 15 minutes, the tapped meal readout, and the marker menu on the same gesture pipeline), and `ChartSummaryValues` (summary values and visible-window event counts). The strand key is the reading's `sourceChannel` when present, falling back to the source id; `isManual` marks `SourceId.MANUAL`; a `ChartRecordRef` carries the record kind (`INSULIN` or `FINGERSTICK`) and id. Built by T10.2 parts 1–2, T10.29 parts A–B, and T10.30 parts B1–B2. |
| `com.ddiary.ui.extension` | Pure Level A extension-slot data and composable slot parameters for `:app-full`: `ChartSlots`, `ChartLineStyle`, and `ChartBackgroundLayer`. |
| `src/main/res/values/strings.xml` | English copy (default resource set). |
| `src/main/res/values-ru/strings.xml` | Russian copy. |

The chart's pure logic and Compose components live in `com.ddiary.ui.chart` and its state holder in `com.ddiary.ui.screen.chart` (parts 1–2 of [T10.2](../tasks/C10/T10.2-ui-core-glucose-chart-canvas.md)); navigation and jump/focus/fullscreen arrive in T10.29 parts A–B, marker layout, drawing, readout events, and summary counts in T10.30 part B1, and marker taps, the marker menu, the tapped-meal readout, and marker TalkBack nodes in T10.30 part B2 (`FullscreenChartScreen` forwards its `onOpenRecord` callback to the canvas and readout layers). `com.ddiary.ui.extension` ships the chart extension slots with part 1 of T10.2. `com.ddiary.ui.udf` is not built by T10.1: it arrives with its first consumer, the state-holder contract in [T10.7](../tasks/C10/T10.7-screen-manual-glucose-entry-and-list.md).
- **Data sources:** `com.ddiary.ui.screen.settings` holds `DataSourcesSection`, `NewSourceInstallationDialog`, and `DataSourcesViewModel` (status line from `ObserveSyncStatusUseCase`, single-flight Refresh with one-shot snackbar effects, and `ConfirmNewSourceInstallationUseCase` only on the user's Import; UI spec 0006).
- **Show on chart and chart marker taps:** `ComposerUiState.pendingShowOnChart` and `ComposerViewModel.onShowOnChart`/`onDiscardConfirmed` close the edited record through the discard guard when dirty and return its stored time and UTC offset; `composerSheet` shows the en/ru `editor_show_on_chart` chip in edit mode, and the app shell switches to Home and sends `ChartNavigationAction.FocusTime` (and leaves fullscreen). `HomeChart` and `FullscreenChartScreen` forward `ChartOpenCallbacks.onOpenRecord` to the record editor for insulin and fingerstick records, and both apps keep the fullscreen route behind the editor so closing returns there. Built by [T11.10](../tasks/C11/T11.10-app-store-wire-3-day-chart.md) part 2 ([UI spec 0004](ui/0004-history-and-edit.md), [UI spec 0006](ui/0006-glucose-chart.md)).
- **Meal form state:** `MealFormUiState` and `MealFormController` hold the composer's meal draft (description, component drafts with stable keys, unit dialog, validation, exact values behind generated text, totals through domain math), one-trace Save with session guard and failure logging; `ComposerDependencies.mealEntryService` is built by `MealWiring.kt` in each app. Built by [T04.10](../tasks/C04/T04.10-log-manual-composite-meal.md) part 2a ([UI spec 0003](ui/0003-manual-meal-logging.md)).
- **Meal form screens:** the composer's Meal tab (first, default for a new entry) renders `MealForm` with `MealComponentRow` (collapsed 52 dp rows), `MealComponentEditor` (name, count stepper, unit chip, macros with inline live-region errors and stacked macro fields at font scale 1.5+), `MealUnitDialog` (built-in localized units plus a typed user unit), and `MealTotalsBar` (one text with the optional whole-meal factor, total macros with deterministic kcal, and the formula); `TypeTabs` and `ComposerSheet` wire the Meal tab into the sheet frame and footer. Built by [T04.10](../tasks/C04/T04.10-log-manual-composite-meal.md) part 2b ([UI spec 0003](ui/0003-manual-meal-logging.md), [UI spec 0013](ui/0013-home-and-app-shell.md)).
- **Meal editor:** `ComposerViewModel.onEditOpened` also loads a manual meal (`ComposerDependencies.mealRepository`; an imported meal opens the read-only view of part B) and `MealFormController.prefill` copies the stored values, exact doubles included, into the form and its opening copy, so an untouched editor is not dirty; Save with no change closes the sheet without writing, and a changed editor writes the stored numbers back through `MealEntryService.edit` ([UI spec 0004](ui/0004-history-and-edit.md) submission rules). Delete (`DeleteRecordPrompt.Meal`), Undo and Save Undo (`UndoSaveUseCase.undoEdit`) work as for the other editors; the "Favourite" button pins or unpins the saved meal (`editor_action_favourite/_in_favourites`, hidden without a name). Built by [T04.24](../tasks/C04/T04.24-history-meal-rows-and-editor.md) part A ([UI spec 0003](ui/0003-manual-meal-logging.md), [UI spec 0004](ui/0004-history-and-edit.md)).
- **History meal rows and imported meal view:** `mapMealRow` builds the meal row from `MealRecord.carbsGrams`/`kcal` (never recomputed): title "%1$s g carbs" or "Carbs not set", subtitle = text or component names, then "×1.5" when the factor is not 1, "· 610 kcal" (rounded for display only), and the source for non-manual meals; every meal row is tappable and goes through `ComposerViewModel.onEditOpened`. An imported meal sets `ComposerUiState.importedMeal` (`ImportedMealUi`, reported grams only): `importedMealView` shows the time, text, `meal_imported_macros` with "—" for an unreported value or `meal_imported_carbs_not_set` (never "0 g"), and the source; only Show on chart and Delete (companion sentence and Undo) are offered, with no fields, Save, or chips, and `isDirty()` is false so close never asks to discard. Built by [T04.24](../tasks/C04/T04.24-history-meal-rows-and-editor.md) part B ([UI spec 0004](ui/0004-history-and-edit.md), [UI spec 0003](ui/0003-manual-meal-logging.md)).
- **Meal form details:** `MealMacrosRow` (the caption "Nutrition per" with a basis chip "<unit> | 100 g" (D185, PR #189) and the three macro fields; storage stays per unit through the exact `*Exact` values, so a basis round trip returns the original numbers), the unit size field (a grams change rescales the per-unit macros relative to the anchor of the last typed macros, D185 (PR #189); a weight typed into blank grams never rescales them, [D186](../journal.md); size chips small / medium / large are removed, [D186](../journal.md)), texture chips, read-only source and dish badges (also in the collapsed row's meta line), and `MealDetailsSection` (whole-meal factor stepper and slider, duration chips, `MealFormUiState.detailsExpanded`). Built by [T04.10](../tasks/C04/T04.10-log-manual-composite-meal.md) part 3 ([UI spec 0003](ui/0003-manual-meal-logging.md)).
- **Repeat meal:** `RepeatMealUseCase(Clock)` is built in each app's `ComposerSlice.kt` and reaches the composer through `ComposerDependencies.repeatMeal`; The "Repeat" button (`editor_action_repeat`) of the meal editor and the imported view calls `RepeatMealController.onRequested` (`ComposerViewModel.repeatMeal`): unsaved edits go through the discard dialog first (`pendingRepeat`), then `RepeatMealController` reads the saved meal by id and opens a new form (no `editingRecordId`, current time, Save logs through `MealEntryService.log`); one load runs at a time and a result is dropped once the sheet closed or reopened. An imported meal's unreported protein or fat stays an empty field, so Save reports it as required, never `0 g`. Built by [T04.15](../tasks/C04/T04.15-repeat-meal-end-to-end.md) ([UI spec 0003](ui/0003-manual-meal-logging.md), [UI spec 0004](ui/0004-history-and-edit.md)).
- **Meal form favourites:** `FavouritesUseCase` is built by `favouritesUseCase(...)` in each app's `MealWiring.kt` and reaches the composer through `ComposerDependencies.favourites`; `MealFormUiState.favourites` is observed while the sheet is open (a read failure logs `ui.meal_favourites_failed` once and leaves the list empty). the favourite chips are part of the "Usually at this time" chips below (a tap is a ready-meal pick), and the star on an expanded component pins or unpins it (a failed write logs `ui.meal_favourite_failed` once and keeps the state). Built by [T04.23](../tasks/C04/T04.23-favourites-in-the-meal-form.md) ([UI spec 0003](ui/0003-manual-meal-logging.md)).
- **Meal form search ([T04.36](../tasks/C04/T04.36-meal-smart-field.md), [T04.37](../tasks/C04/T04.37-meal-inline-search-and-smart-chips.md), D174, D178, [T04.22](../tasks/C04/T04.22-meal-suggestions.md)):** `SuggestMealsUseCase` is built by `suggestMealsUseCase(...)` in each app's `MealWiring.kt` and reaches the composer through `ComposerDependencies.suggestMeals`. The form has one single-line field at its top (`MealSearchField`); `onSearchFocusChanged` and `onSearchChanged` drive `MealFormUiState.search` (`MealSearchState.active` is focus or text, and while it is active the results replace the chips and the rest of the form, so there is no separate page), and `onSearchChanged` runs the only lookup, `SuggestMealsUseCase.search`, debounced by 250 ms (an empty query runs at once and returns the newest meals and components); a newer query cancels the older job, and a result is applied only while the field holds its query (`MealSearchState.resultsQuery`). The results show up to 3 past meals (carbs from `MealRecord.carbsGrams`), up to 5 foods (history first, then the library) and the row `New food "<text>"`; ranking stays in `:diary` (D162). A meal pick on an empty form sets the name (`description`), components (fresh keys, exact doubles), portion factor, and duration; with components it appends the components and keeps the form's factor, duration, and name. A food pick adds the component with its macro source and texture and expands its sheet; clear and back (`onSearchClosed`) leave the form unchanged; an unfocused empty field is idle again. The name is optional (`description`, edited in Meal details); Save sends `mealTextOrAuto` (the component names joined by ", " when blank). The search clears on a pick and when the sheet closes or reopens; a failure logs `ui.meal_suggest_failed` once (redacted, never the query) and leaves the form usable. A title-only meal in the Repeat list fills the field with its title and offers "Save without parsing" ([D186](../journal.md)); size chips are removed; the editor's Save of a title-only meal saves it with the field text as the title ([T04.41](../tasks/C04/T04.41-title-only-meals.md)).
- **Meal form Repeat list ([T04.37](../tasks/C04/T04.37-meal-inline-search-and-smart-chips.md), [T04.39](../tasks/C04/T04.39-meal-suggestion-list.md), D178, D180):** `SuggestQuickMealsUseCase` is built in each app's `ComposerSlice.kt` and reaches the composer through `ComposerDependencies.quickMeals`; `MealFormUiState.quick` is fed by one observation of it while a new sheet is open (a read failure logs `ui.meal_quick_failed` once and leaves the list absent) and stopped when the sheet closes. `MealRepeatList` shows it under the field while the search is idle and the form is a new one, with the search result row (`suggestionRow`) and a reason under each name, at most 3 rows once the form has components; `onQuickMealPicked` shares `applyMealPick` with the search meal pick, so ranking and the pick rule stay out of `:ui-core` beyond that call. The favourite list (`MealFormUiState.favourites`) now only drives the component star. **Together rows (T04.40, D183):** `SuggestTogetherUseCase(dependencies.mealRepository)` is built in `ComposerViewModel`; `MealForm` calls `refreshTogether(addedNames)` from a `LaunchedEffect` on the added names (new forms only), which fills `MealFormUiState.together` (a read failure logs `ui.meal_together_failed` once); `MealTogetherList` shows it before the Repeat list when the form has components and rows exist, and `onTogetherPicked` appends through `applyMealPick`.
- **Chart empty-state existence read:** when the 3-day chart window has no readings, `ChartViewModel` checks for older standard-visible readings through the bounded `GlucoseRepository.observeHasReadingsBefore(utcEpochMs = ...)` port read (no source) wired through `ChartDependencies`; it never subscribes to the whole-table `observeReadings()` observation (T03.16).

## Build, Module, and Exact Dependencies

The module is an **Android library**, not a KMP module: plugin `com.android.library` with the built-in Kotlin of Android Gradle Plugin **9.2.1** and `org.jetbrains.kotlin.plugin.compose` **2.4.21**; `namespace = "com.ddiary.ui"`, `compileSdk = 36`, `minSdk = 26`, `buildFeatures { compose = true }`, and Java **17** source/target compatibility (matching `:app-store` and the JVM 17 KMP targets, [journal D103](../journal.md)). The [architecture 2.2](../architecture.md#22-module-catalog-kmp-vs-android) catalog row is `:ui-core`, level `A`, target `Android`, component `C10`, role `ui`; `:arch-test` library-placement and import rules must cover the new package.

### Dependencies declared by T10.1

Only the approved D54 family and the project modules are used by T10.1; the T10.7 additions reuse the already-approved coroutine version from D52/D101. No new library is introduced by this spec.

| Coordinate | Version | Why T10.1 needs it | Approval |
| :--- | :--- | :--- | :--- |
| `androidx.compose:compose-bom` | `2026.02.01` | Aligns all Compose artifacts | D54, D89 |
| `androidx.compose.ui:ui` | via BOM (`1.10.4`) | `Color`, `Dp`, and base UI types used by the theme | D54 |
| `androidx.compose.foundation:foundation` | via BOM (`1.10.4`) | `isSystemInDarkTheme` and base UI primitives | D54 |
| `androidx.compose.material3:material3` | via BOM (`1.4.0`) | Theme, text fields, buttons, dialogs, pickers | D54 |
| `project(":core:common")` | workspace | `AppLocale` for locale resolution (the other technical ports arrive with T10.7) | Architecture 2.2; ADR 0007 |
| `project(":core:domain")` | workspace | `DisplayUnit`, `GlucoseValue`, and `EventTime` for the formatting API | Architecture 2.2; ADR 0007 |
| `testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.4.21")` | `2.4.21` | JVM unit tests for formatters and locale resolution | Kotlin toolchain |

### Additions in T10.7 (screen implementation)

| Coordinate | Version | Why T10.7 needs it | Approval |
| :--- | :--- | :--- | :--- |
| `project(":diary")` | workspace | `GlucoseEntryService`, `ObserveGlucoseReadingsUseCase`, `GlucoseRepository`, `GlucoseInput`, `GlucoseReading` | Architecture 2.2; ADR 0007 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | `1.11.0` | `StateFlow`, `viewModelScope`, one-shot effects | D52, D101 |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `2.9.4` | `viewModel()` and screen-scoped state holder | D54 |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.9.4` | `collectAsStateWithLifecycle()` in the composable | D54 |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.11.0` | State-holder JVM tests with `runTest`/`TestDispatcher` | D52, D101 |

### Additions in T11.28 (app shell)

No new `:ui-core` dependency: the bottom bar and scaffold building blocks use only Compose and Material 3. `BackHandler` lives in each app's `AppShell`, and both apps already declare `androidx.activity:activity-compose` `1.12.4` (D54).

### Additions in T04.33 (meal photos)

`androidx.activity:activity-compose` `1.12.4` joins `:ui-core` (the apps already declare it, D54, D132): `rememberLauncherForActivityResult` runs the system camera (`TakePicture` into a private cache file through the app's `FileProvider`) and the system photo picker (`PickVisualMedia`); no camera permission and no camera library. `FileProvider` itself comes from `androidx.core`, which Compose already brings. The capture step uses only the framework (`BitmapFactory`, `ExifInterface`).

### Additions in T04.34 (barcode scan)

No new `:ui-core` dependency: the scanner and the Ktor engine are declared in the two apps (`app-store/build.gradle.kts` and `app-full/build.gradle.kts`, inline like every coordinate; the build has no version catalog), and `:ui-core` sees only the small ports `BarcodeScanner`, `BarcodeNoteStore` and `MealBarcodeSupport` (with `BarcodeFoodLookup` from `:diary`). `com.google.android.gms:play-services-code-scanner` `16.1.0` (a new dependency group, owner-approved in [D175](../journal.md), D132) runs the Google code scanner in its own Play services screen; it needs no camera permission and returns only the barcode value, so the scanned image never reaches the app. `GmsBarcodeScannerAdapter` (per app) implements `BarcodeScanner`; `available` is false without Play services, so the "Scan barcode" row is absent. `gradle/verification-metadata.xml` carries the scanner and its transitive artifacts. The "note shown" flag lives behind the `BarcodeNoteStore` port in the private `ddiary_hints` preferences file. Each app builds the Open Food Facts adapter (`:food:openfoodfacts`, Ktor Android engine, created on the first lookup) in `BarcodeWiring.kt` and passes `MealBarcodeSupport` in `ComposerDependencies`.

### Additions in T10.28 (Compose UI tests)

| Coordinate | Version | Why T10.28 needs it | Approval |
| :--- | :--- | :--- | :--- |
| `androidx.compose.ui:ui-test-junit4` | via BOM (`1.10.4`) | JVM Compose UI tests with `createComposeRule` | D127 |
| `androidx.compose.ui:ui-test-manifest` | via BOM (`1.10.4`) | `debugImplementation` test activity manifest for Compose UI tests | D127 |
| `org.robolectric:robolectric` | `4.18.1` | Runs the UI tests on API 36 in the JVM without an emulator | D127 |

`:meal-ai` is in the catalog's allowed set but is added only by the first task that needs meal analysis; EP01 does not, so it is not declared "for later".

**Do not add** without a new owner approval: `navigation-compose`, `material-icons-*`, a dependency-injection framework, an image loader, or `appcompat` (the EP02 locale-switch mechanism is not chosen here).

### Verification wiring (part of T10.1)

`com.android.library` is not a KMP module, so the KMP `jvmTest`/detekt wiring does not see it. `:ui-core` reuses the shared harness delivered by T06.10 (PR4.5a): the bare `testDebugUnitTest` task in `scripts/check.js` and the `com.android.library` detekt hook in the root build already cover every Android library module. T10.1 only wires what is specific to `:ui-core`:

- add `:ui-core:assembleDebug` to `scripts/check.js`;
- add `:ui-core` to `settings.gradle.kts` and ensure `checkModuleDependencies` sees the new include;
- add `com.ddiary.ui` to the `:arch-test` import/placement coverage.

Until that wiring exists, T10.1's Done when is not met even if the module compiles locally.

### Compose UI test setup (T10.28)

`ui-core/build.gradle.kts` enables `testOptions.unitTests.isIncludeAndroidResources = true` and declares `ui-test-junit4` as `testImplementation`, `ui-test-manifest` as `debugImplementation`, and `robolectric` `4.18.1` as `testImplementation`; the verification metadata records their resolved artifacts (D127). Screen UI tests live in `src/test/kotlin` with `createComposeRule` and `RobolectricTestRunner` on API 36, use fakes of the `:diary`/`:common` ports, and run in `:ui-core:testDebugUnitTest` in `node scripts/check.js` and CI without an emulator. They cover the screen spec's states, dialogs, and accessibility rules alongside the state-holder tests.

## Material 3 Theme Tokens

`DdiaryTheme` wraps `MaterialTheme` with the fixed [design system](ui/design-system.md) tokens and follows the system light/dark setting (`isSystemInDarkTheme()`). Dynamic color (Material You) is **not** used, so the neutral out-of-range marker and the data colours keep a predictable contrast. The design system owns every token value; this section names the tokens and their roles. Files follow one responsibility each ([D124](../journal.md)): colour scheme (`DdiaryColors.kt`), data colours (`DdiaryDataColors.kt`), typography (`DdiaryTypography.kt`), dimensions and shapes (`DdiaryDimensions.kt`), and the entry point (`DdiaryTheme.kt`).

### Color scheme ([design system 2.1](ui/design-system.md#21-ui-scheme-level-a-ui-core))

Light and dark `ColorScheme`s set `background`, `surface`, `surfaceContainer`, `onSurface`, `onSurfaceVariant`, `outline`, `outlineVariant`, `primary`, `onPrimary`, `primaryContainer`, and `onPrimaryContainer` to the design-system values. The `error` family (`error`, `onError`, `errorContainer`, `onErrorContainer`) stays at the Material 3 baseline; roles the design system does not list keep their Material 3 defaults until a screen needs them. `DdiaryColors.from(colorScheme)` maps the Level A display tokens onto these roles:

| Token | Value / mapping | Use |
| :--- | :--- | :--- |
| `glucoseValue` | `onSurface` | Primary glucose number in the list |
| `glucoseUnit` | `onSurfaceVariant` | Unit label and secondary metadata |
| `outOfRangeContainer` | `surfaceContainer` | Neutral out-of-range marker background |
| `outOfRangeContent` | `onSurfaceVariant` | Neutral out-of-range marker text |
| `validationError` | `error` | Inline field error text and border |
| `validationErrorContainer` / `validationErrorOnContainer` | `errorContainer` / `onErrorContainer` | Error banner background and text |
| `screenBackground` | `background` | Screen surface |
| `divider` | `outlineVariant` | List separators |
| `warning` | fixed `#8F5E00` (light) / `#C98E0A` (dark), chosen by the scheme's background luminance; not a Material role | The stale age line and the overdue basal clock, always with text ([design system 2.1](ui/design-system.md#21-ui-scheme-level-a-ui-core)) |

The out-of-range marker is **never** styled with `error` or any alarm/red treatment ([docs/spec.md 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a)).

### Data colours ([design system 2.2](ui/design-system.md#22-data-colours-level-a-ui-core))

`DdiaryDataColors` is an immutable theme extension provided through the `LocalDdiaryDataColors` composition local and read only through `DdiaryTheme.dataColors`. It carries the six Level A tokens `dataGlucose`, `dataFingerstick`, `dataInsulin`, `dataMeal`, `dataActivity`, and `dataSleep` for the light and dark schemes; every one is paired with its mark shape or label. Range colours ([design system 2.3](ui/design-system.md#23-range-colours-level-b-full-only)) are Level B and never exist in `:ui-core`.

### Typography ([design system 3](ui/design-system.md#3-typography))

`DdiaryTheme` installs the token styles on their Material 3 bases, and `DdiaryTypography.from(MaterialTheme.typography)` exposes them to screens: `valueHero` (`displayMedium`, 56/64 sp), `valueLarge` (`headlineMedium`, 28/36 sp), `valueTile` (`titleLarge`, 22/28 sp), `title` (`titleMedium`, 16/24 sp), `body` (`bodyLarge`, 16/24 sp), `label` (`labelLarge`, 14/20 sp), and `meta` (`bodySmall`, 12/16 sp). The numeric tokens (`valueHero`, `valueLarge`, `valueTile`, `meta`) enable tabular figures (`fontFeatureSettings = "tnum"`) so values align. Text scales with the system font size up to 200%.

### Dimensions and shapes ([design system 4](ui/design-system.md#4-spacing-size-and-shape))

`DdiaryDimensions` holds the 4 dp grid and the touch targets; `MaterialTheme.shapes` carries the shape tokens.

| Token | Value | Use |
| :--- | :--- | :--- |
| `space1` / `space2` / `space3` | `4.dp` / `8.dp` / `12.dp` | Grid steps |
| `space4` / `space6` / `space8` | `16.dp` / `24.dp` / `32.dp` | Grid steps |
| `screenPadding` | `16.dp` | Screen content inset |
| `sectionGap` | `24.dp` | Between sections |
| `tileGap` | `8.dp` | Between tiles |
| `minTouchTarget` | `48.dp` | Every interactive element |
| `primaryActionHeight` | `56.dp` | Primary action buttons |
| `listRowMinHeight` | `56.dp` | `TimelineRow` on Home and History |
| `shapes.small` | `8.dp` corners | Fields, chips, marker container |
| `shapes.medium` | `12.dp` corners | Tiles and cards |
| `shapes.extraLarge` | `28.dp` corners | Dialogs and bottom sheet top corners |

Text and essential icons meet WCAG AA contrast (4.5:1 for normal text) in both schemes; the measured contrast record is in [design system 2.4](ui/design-system.md#24-validation-record).

## Localization (`en` / `ru`) and `AppLocale`

- **Resource structure:** English is the default in `res/values/strings.xml`; Russian is `res/values-ru/strings.xml`. Any future locale adds another `values-<tag>` set. Android's resource fallback shows English when a translation is missing; reviewers treat a missing `ru` key as a defect, not a fallback.
- **Key convention:** `common_*` for shared actions (`common_save`, `common_cancel`, `common_retry`), `<screen>_*` for a screen, and `*_content_description` for accessibility-only copy. Keys and both texts are listed in the screen spec ([0001-manual-glucose.md](ui/0001-manual-glucose.md)); the module spec does not duplicate the copy table.
- **No hardcoded copy:** no user-facing literal in Kotlin, including errors, dialog buttons, empty states, progress labels, and content descriptions. Sentences are complete resources with positional placeholders (`%1$s`), never concatenated in code. Counts use `<plurals>`.
- **`AppLocale` resolution:** `com.ddiary.ui.locale` exposes a pure function equivalent to `resolveLocale(appLocale: AppLocale, systemLocale: Locale): Locale`:
  - `AppLocale.SystemDefault` -> `systemLocale` (the Android system locale in EP01).
  - `AppLocale.Explicit(tag)` -> `Locale.forLanguageTag(tag)`; if the tag is malformed or unsupported, fall back to `systemLocale`, then to `Locale.ENGLISH`.
  - Supported translations in EP01 are `en` and `ru`; `resolveLocale` is unit-tested for `SystemDefault`, `Explicit("ru")`, `Explicit("en")`, and an unsupported tag.
- **EP01 wiring:** the composition root passes `AppLocale.SystemDefault`; there is no settings UI and no runtime language switch. `AppLocale.Explicit` is already accepted by the resolver, but overriding Android resources for it is an EP02 settings concern; no `appcompat` or locale-API dependency is added now.
- **Formatting locale:** all number, date, and time formatting uses the resolved `Locale`. The UI never hardcodes `.`/`,` or a date pattern.

## `DisplayUnit` Formatting API

`com.ddiary.ui.format` owns presentation only. It never classifies plausibility, stores values, or writes readings; classification and validation stay in `:diary`/`:core:domain`.

```text
GlucoseFormatter(locale: Locale, unitLabels: UnitLabels)
  format(value: GlucoseValue, unit: DisplayUnit): String
  formatValue(value: GlucoseValue, unit: DisplayUnit): String
  formatUnit(unit: DisplayUnit): String
  formatRange(minMgDl: Double, maxMgDl: Double, unit: DisplayUnit): String
  parse(text: String, unit: DisplayUnit): GlucoseInputParseResult
  formatEventTime(eventTime: EventTime): String
```

The reading header styles the value and unit with different typography tokens, so `formatValue` and `formatUnit` expose the same formatter pieces separately; `format` joins them with the non-breaking space.

- **`mg/dL`:** display the nearest whole number using `kotlin.math.round` (half-to-even, the rounding used by `:core:domain`), with no decimal places and no grouping separators. The stored value is not rounded: a value entered as `5.5 mmol/L` stays the exact `mg/dL` product.
- **`mmol/L`:** display `GlucoseValue.mmolL` with exactly one decimal place. Do not re-round in the UI; `:core:domain` already rounds the derived value to `0.1` with `kotlin.math.round` (half-to-even, [docs/specs/0001-core-domain.md](0001-core-domain.md)).
- **Examples:** `124 mg/dL`; `6.9 mmol/L` (in `ru`, `6,9` with the localized unit label); a stored `500 mg/dL` bound formats as `27.7 mmol/L` because `500 / 18.0182 = 27.7497` rounds to `27.7`. The displayed range therefore comes from the same formatter as a reading, never from a hand-written second number.
- **Unit labels** (`mg/dL`, `mmol/L` and their `ru` equivalents) are string resources supplied to the formatter as `UnitLabels`; the formatter itself contains no copy. The number is separated from the unit by a non-breaking space.
- **Input parsing** (`parse`) is UI-owned text parsing:
  - trims surrounding whitespace; empty/blank -> `Empty`;
  - accepts an optional leading `-` or `+`, `.` or `,` as the single decimal separator, and rejects grouping separators, exponent notation, whitespace inside the number, letters, or more than one separator;
  - unparseable or non-finite -> `NotANumber`; parsed value `<= 0` -> `NotPositive`;
  - valid input -> `Valid(GlucoseValue.fromMgDl(...))` for `mg/dL`, or `Valid(GlucoseValue.fromMmolL(...))` for `mmol/L`. The conversion is a `:core:domain` call, never arithmetic in UI code.
- **Range formatting:** formats the two domain bounds through the same numeric rule and joins them with an en dash: `30–500 mg/dL`; in `mmol/L` the bound values format as `1.7–27.7`. The bounds are supplied by the caller from the plausible-range definition in `:core:domain`; the UI must not hardcode `30`, `500`, or `18.0182`. The bounds are public as `MIN_PLAUSIBLE_MG_DL`/`MAX_PLAUSIBLE_MG_DL` in `:core:domain` ([T01.17](../tasks/C01/T01.17-expose-glucose-plausible-range.md)), so classification and the displayed dialog range share one source.
- **Time formatting:** derive a local time from `EventTime(utcEpochMs, utcOffsetSeconds)` only (`Instant.ofEpochMilli(utcEpochMs).atOffset(ZoneOffset.ofTotalSeconds(utcOffsetSeconds))`) and format with a locale-aware date/time formatter. Never use `TimeZone.getDefault()` or the system clock for a stored instant.
- **Local date/time conversion (`com.ddiary.ui.time`):** the state holder receives a `LocalDateTimeConverter` and calls `toEventTime(localDateTime)` for an edited local date and time. The interface lives in `:ui-core` (`com.ddiary.ui.time`, built by T10.1); the Android implementation `DeviceZoneLocalDateTimeConverter` also lives in `:ui-core` and takes a `ZoneId`. It resolves the date and time in the zone (`ZonedDateTime.of(localDateTime, zoneId)`) and returns `EventTime(zoned.toInstant().toEpochMilli(), zoned.offset.totalSeconds)`. The composition root passes `ZoneId.systemDefault()`; the state holder never calls `ZoneId.systemDefault()` or `TimeZone.getDefault()`. The implementation and its tests use java.time's current zone rules; tests use a fixed `ZoneId` (for example `Europe/Warsaw`). A local time in a DST gap is shifted forward by the zone rules and a time in an overlap keeps the earlier offset; the UI does not invent an offset.
- **Tests:** both units, rounding boundaries (`x.5`), `ru` decimal comma, `en` decimal point, empty/not-a-number/non-positive parsing, valid mmol/L round-trip (`6.9` in -> `6.9` out), range text, `EventTime` formatting across a positive and a negative offset, and local date-time conversion where a local time just before and just after a DST change yields different offsets (for example `Europe/Warsaw` 2026-03-29 01:59 -> +01:00 and 03:00 -> +02:00).

## UDF Screen and ViewModel Contract

**State**

- Each screen has one immutable `UiState` type. It contains only Kotlin/domain values (no Android `Context`, `Resources`, `Drawable`, or `Uri`), so the state holder is JVM-testable.
- The state holder exposes `val state: StateFlow<UiState>`, backed by a private `MutableStateFlow` updated atomically. No second mutable source of truth, no mutable objects inside `UiState`.
- Dialog visibility and a pending out-of-range confirmation live in `UiState`, so a configuration change does not silently dismiss them.
- One-shot effects (snackbar, focus request, navigation) use a private `Channel<UiEffect>` exposed as `Flow<UiEffect>`; they are not replayed on recomposition. Effects contain no user health values.

**State holder**

- The screen `ViewModel` extends `androidx.lifecycle.ViewModel`, takes all dependencies through its constructor (including `LocalDateTimeConverter`), and uses `viewModelScope`; it never imports Compose UI, reads Android resources, or constructs `:core:data` types. JVM tests set the main dispatcher with `Dispatchers.setMain` and use `runTest`.
- The state holder receives the current `DisplayUnit` through its constructor. EP01's composition root passes `DisplayUnit.MG_DL`, the default of the (not-yet-built) display-unit setting; EP02 reads the stored setting. The screen never chooses or persists the unit itself.
- The state holder converts an edited local date and time only through the injected `LocalDateTimeConverter`; "now" uses `Clock.nowUtcEpochMs()` and `Clock.currentUtcOffsetSeconds()`. It never reads the system zone directly.
- User actions are explicit methods. The composer sheet uses `onOpened`, `onTabSelected`, `onNowClicked`, `onEarlierClicked`, `onTimeChipClicked`, `onDateSelected`, `onTimeSelected`, `onDatePickerVisibilityChanged`, `onTimePickerVisibilityChanged`, `onValueChanged`, `onSaveClicked`, `onOutOfRangeConfirmed`, `onOutOfRangeDismissed`, `onDismissRequested`, `onDiscardConfirmed`, and `onDiscardDismissed`, and its record-actions controller exposes `onDeleteRequested`, `onDeleteDismissed`, `onDeleteConfirmed`, and `onUndo`; Home uses `onRetryLoad` and receives an injected minute tick flow collected in the state holder, driven from `Clock` (the age refreshes at least once a minute while Home is visible; navigation lives in each app's shell state holder). History uses `onRetryLoad`, `onLoadEarlier`, and `onSearchQueryChanged`: the search text lives in `HistoryUiState` so it survives rotation and bottom-bar switches, the search field is hidden when the diary has no records, and the no-result message is a polite live region; leaving History by back clears the search in the app shell. A failed History load or search logs `ui.history_load_failed` once per observation attempt with its `TraceId` and never the query text or health data ([UI spec 0004](ui/0004-history-and-edit.md)). Composables forward events; they do not contain business logic.
- The state holder calls `:diary` services and pure `:core:domain` functions for **every saved or analytic number**. The UI owns only text parsing, transient state, and formatting. It never reimplements a plausibility boundary, unit conversion, rounding rule, or storage rule.

**Save action**

1. Parse the field (local validation; no I/O). Invalid input sets an inline error and stops.
2. Build the `EventTime` from the selected local date/time through the injected `LocalDateTimeConverter`, which returns the instant plus the UTC offset in effect at that local date and time (so a backdated reading across a DST change stores the correct offset). Default "now" uses `Clock.nowUtcEpochMs()` and `Clock.currentUtcOffsetSeconds()`; the state holder never calls the system zone.
3. Create **one** `TraceId` for this Save action: `TraceId(idGenerator.nextId())`. The composition root supplies an `IdGenerator` whose output satisfies `TraceId`'s lowercase, hyphen-separated format (for example a lowercase UUID). A new tap on Save creates a new `TraceId`; the confirming retry of the same Save action reuses the same one.
4. Call `GlucoseEntryService.record(GlucoseInput(...), traceId)` with the parsed value's canonical `mgDl`, `SourceId.MANUAL`, no `externalId`, no `sourceFlag`, and `outOfRangeConfirmed = false`. The canonical value comes from the parsed `GlucoseValue`; the UI never converts again.
5. On `DomainError.Validation(OUT_OF_RANGE_CONFIRMATION)`, show the neutral confirmation dialog (no write has happened). Confirm calls the service again with `outOfRangeConfirmed = true` and the same `TraceId`; dismiss clears the pending state and keeps the input, with no write.
6. On success, the composer sheet closes and its next opening starts fresh; it emits a one-shot saved effect for the shell's "Saved" snackbar and Home updates reactively. On `DomainError.Storage` (or any other failure), keep the entered value and time and show the generic save-error message. Do not log a `DomainError.Storage` that `GlucoseEntryService` already logged; log `ui.manual_glucose_save_failed` only for an unexpected save failure that the service did not log.

**Errors and logging**

- `DomainError.Validation(GLUCOSE_VALUE)` -> inline value error; `EVENT_TIME` cannot arise from the pickers but, if it does, falls back to the generic save error; `OUT_OF_RANGE_CONFIRMATION` -> the dialog above.
- `DomainError.Storage` -> generic save error; no partial row exists because the write is atomic in `:diary`/`:core:data`. `GlucoseEntryService` already logs this failure as `diary.glucose_write_failed` with the same `TraceId`; the ViewModel must not log it a second time.
- Home load-observation failure -> load-error banner with a retry action; a previous successful reading and records stay visible. A load/retry attempt is an entry point too: create one `TraceId` per attempt before starting the collection and log `ui.home_load_failed` with it on failure.
- History load-observation failure -> load-error banner with a retry action; previously loaded days stay visible. A load/retry attempt is an entry point too: create one `TraceId` per attempt before starting the collection and log `ui.history_load_failed` with it on failure ([UI spec 0004](ui/0004-history-and-edit.md)).
- All logging goes through the `Logger` port only. Event codes: `diary.glucose_write_failed` (service-owned, already logged), `ui.home_load_failed` (Home UI read failure), `ui.history_load_failed` (History UI read failure), `ui.chart_load_failed` (chart window or older-day load observation failure, once per attempt with its `TraceId`; a newer jump cancels the previous load and its late result is ignored), `ui.chart_activity_load_failed` (activity band read failure, once per observed range with a `TraceId`; the band is absent and the glucose chart is untouched, [UI spec 0018](ui/0018-activity-band-and-manual-activity.md)), `ui.chart_sleep_load_failed` (the same for the fullscreen sleep strip), `ui.manual_glucose_save_failed` only for an unexpected save failure that the service did not log, `diary.meal_write_failed` (service-owned, logged by `MealEntryService`), `ui.meal_save_failed` (meal form, only for an unexpected save failure that the service did not log), `diary.record_delete_failed`, `diary.record_restore_failed`, and `diary.record_undo_failed` (service-owned delete, restore, and Save-undo writes), and `ui.record_delete_failed`, `ui.record_restore_failed`, and `ui.record_undo_failed` only for an unexpected failure of those actions that the use-case did not log ([UI spec 0013](ui/0013-home-and-app-shell.md), [UI spec 0001](ui/0001-manual-glucose.md), [UI spec 0004](ui/0004-history-and-edit.md), [UI spec 0006](ui/0006-glucose-chart.md), [T04.19](../tasks/C04/T04.19-delete-restore-and-undo.md)). Records carry severity `ERROR`, a timestamp from `Clock`, `RedactedError.from(throwable)`, and the operation's `TraceId`. Never log the glucose value, the event time, the meal text, or any other health data. Cancellation and fatal `Error` are rethrown, not logged ([ADR 0008 Decision 7](../adr/0008-error-logging-foundation.md)).
- The state holder maps failures to typed state (an error enum/key), not to already-localized strings; the composable resolves resources.

## Level A Extension Slots for `:app-full`

- `:ui-core` exposes **pure Level A** slots: plain composable parameters for screens that need header/footer content, including `GlucoseHeader`'s optional `trailing`, `delta` and `headerMeta` slots (default `null`; trailing renders after the value, delta in the line under the value, headerMeta lines in the info popup (D159)), and for the chart the immutable `com.ddiary.ui.extension.ChartSlots` data. `ChartSlots` has a nullable `lineStyle: ((ChartPoint) -> ChartLineStyle)?` defaulting to `null`, meaning the canvas uses `DdiaryTheme.dataColors.dataGlucose` as the neutral Level A line colour, a `background: ChartBackgroundLayer?` defaulting to `null` (a `fun interface` drawn behind the line over `DrawScope` with the viewport and geometry as parameters), and `headerTrailing: (@Composable () -> Unit)?`, `headerDelta: (@Composable () -> Unit)?`, `headerMeta: (@Composable () -> Unit)?`, and `extraTiles: (@Composable () -> Unit)?` slots defaulting to `null`. Defaults are empty/no-op. `ChartLineStyle` carries `color` and a Level A `widthScale: Float = 1f`; the canvas evaluates the line style per segment and draws each segment with the base line width multiplied by `widthScale`, so the neutral default `1f` keeps the standard stroke and `:app-full` can request thicker segments for UI spec 0014 (T10.29 part A).
- The Level A stat tile (`statTile` in `com.ddiary.ui.screen.home`) is public and reused by `:ui-full` tiles so both editions share the same tile anatomy.
- Home's Meal tile (EP02b, [T04.26](../tasks/C04/T04.26-home-last-meal-tile.md)) sits between Insulin and Last 24 h and shows the newest active meal from `HomeReadModel.lastMeal`: carbs with the portion factor, "Carbs not set" for an imported meal without carbs, and its age; a tap calls `HomeActions.onRecordClick` with the meal id, the same callback History rows use.
- Home takes `ChartSlots` as a parameter supplied by the app: `headerTrailing` feeds the reading header's `trailing` slot, `headerDelta` its delta line, `headerMeta` renders as extra lines in the reading header's info popup (D159), and `extraTiles` renders in Home's tiles area after the stat tiles. Both the Home chart card and the fullscreen chart receive the same chart state holder and slots, so the window survives the fullscreen route and rotation.
- `:app-store` passes the defaults. `:app-full` maps Level B range colours/background and header content and Level F forecast/What-if rendering into the generic slots and composes the extra header and tile content ([T10.32](../tasks/C10/T10.32-ui-full-level-b-basics.md)). `:ui-core` never imports a Level B/F type, never reads B/F data, and never branches on edition or a runtime feature flag.
- Slots receive render data from the caller; they never query repositories or services. A slot that needs B/F computation belongs in `:app-full`, not here.
- A Level F history-event slot is **out of scope** until [architecture 7.4](../architecture.md#7-open-questions) is resolved.

### Decided for EP02 (ADR 0004 amendment, D121)
- **Theme:** the [design system](ui/design-system.md) replaces the baseline scheme with fixed brand tokens; T10.23 landed the colours, data colours, typography, dimensions, and shapes described above.
- **No new dependencies:** navigation is Compose state, icons are vector resources in the repository, and photo thumbnails use the platform decoder; the "Do not add" list above stays.
- **Shell per app:** each app owns its `AppShell` wiring, destination state, back handling, and composition root; the shared Level A scaffold/inset layout (`shellScaffold`), bottom bar items, placeholder screens, and Home (`HomeScreen`, `GlucoseHeader`, `HomeChartCard`, `TimelineRow`, `HomeViewModel`) live in `:ui-core` (T11.28). Its extension points are plain Level A parameters (extra tiles, chart overlays, a header badge, the `SettingsAppInfo.fullSections` slot rendered before the Other group, the `SettingsAppInfo.dataSourceRows` slot rendered after the Data sources rows, and the `LocalHeaderSourceLabel` composition local that lets `:app-full` replace the header info popup's age line for one source, and the `LocalHeaderSourceLink` composition local that adds one link (`HeaderSourceLink`: label and action) under it for that source, closing the popup when it is tapped; all default to nothing); Level B/F content comes from `:ui-full`. The EP01 start screen is retired; the Glucose form lives in the composer sheet.

## Constraints and Invariants

- Level A only: zero dependencies on `:core:data`, SQLDelight/database drivers, Level B (`:insights`), or Level F (`:data-f`, `:calibration`, `:model`, `:forecast`, `:cgm-direct`) modules. `:app-store` must remain free of B/F code and permissions transitively.
- All data access goes through `:diary` use-cases/ports (or `:meal-ai` for meal analysis); composition roots wire implementations.
- No raw logging, no health-data logging, no system clock calls for stored instants, and no direct system-zone calls in a state holder (the injected converter isolates them); no network access.
- The module is presentation + accessibility + localization + formatting only. It never interprets glucose values, recommends doses, or gives clinical advice; out-of-range readings are neutral and explicitly marked.
- Every screen has an owner-approved spec under `docs/specs/ui/` before implementation; the spec, not this module spec, owns its copy and states.
- `node scripts/check.js` must pass, including `checkModuleDependencies`, `:arch-test`, `detektAll`, and JVM tests.

## Out of Scope

- The 3-day chart canvas and its zoom/markers ([T10.2](../tasks/C10/T10.2-ui-core-glucose-chart-canvas.md)).
- The Manual Glucose Entry & List screen itself ([0001-manual-glucose.md](ui/0001-manual-glucose.md), [T10.7](../tasks/C10/T10.7-screen-manual-glucose-entry-and-list.md)).
- Other Level A screens (insulin, meals, history, settings) and the EP02 settings UI, including the unit toggle and explicit locale selection.
- Brand palette, dynamic color, dark-theme manual selection, notifications, widget, and watch surfaces.
- Level B/F screens, overlays, alerts, and notification copy in `:app-full`.
