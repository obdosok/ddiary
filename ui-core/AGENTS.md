# ui-core/AGENTS.md — `:ui-core` component rules

Component-specific guidance for the shared Level A Android/Compose UI module. It adds to [AGENTS.md](../AGENTS.md) and never contradicts it; the root file stays the law. See [ADR 0004](../docs/adr/0004-shared-level-a-ui-and-localization.md), [ADR 0007](../docs/adr/0007-layered-adapters-and-per-entity-entry-services.md), [ADR 0008](../docs/adr/0008-error-logging-foundation.md), [architecture 2.2](../docs/architecture.md#22-module-catalog-kmp-vs-android), the `:ui-core` module spec ([T10.5](../docs/tasks/C10/T10.5-spec-ui-core-module.md)), and [docs/specs/ui/README.md](../docs/specs/ui/README.md).

## 1. Strict dependency boundary

- `:ui-core` is a Level A module consumed by both `:app-store` and `:app-full`. It depends only on the Level A domain/use-case modules named by ADR 0004 (`:core:domain`, `:diary`, `:meal-ai`) plus the `:core:common` technical kernel that ADR 0007 split out; the enforced [architecture 2.2 catalog row](../docs/architecture.md#22-module-catalog-kmp-vs-android) lists exactly these four.
- Never depend on `:core:data`, SQLDelight or any database driver, a Level B module (`:insights`), a Level F module (`:data-f`, `:calibration`, `:model`, `:forecast`, `:cgm-direct`), or an ingestion/platform adapter. `:app-store` must stay free of Level B/F code and permissions transitively.
- Reach data only through `:diary` use-cases and repository ports (and `:meal-ai` for meal analysis). Composition roots construct `:core:data` adapters and platform ports and pass only `:diary`/`:meal-ai` interfaces into this module.
- No runtime flags (`FeatureCapabilities`) hide Level B/F features here. An absent feature is a build-time absence. Level B/F screens, notifications, and chart overlays live in `:app-full`.

## 2. Unidirectional data flow and screen-spec-first

- A screen or flow is implemented only after an **owner-approved** spec exists under [docs/specs/ui/](../docs/specs/ui/README.md) and the task is `ready`. The spec is the review baseline; do not invent fields, copy, states, or behavior in code.
- Each screen has one immutable `UiState` exposed as `StateFlow<UiState>` and updated atomically. Mutable state stays private to the state holder. Dialog visibility and pending confirmations are state, not ad-hoc composable flags. Exception ([D160](../docs/journal.md)): a short-lived popup or menu that only shows information or navigates (the header info popup, the chart marker menu) may keep its visibility in the composable with `rememberSaveable`, so it survives rotation; anything that changes data or holds unsaved input stays in `UiState`.
- One-shot effects (snackbar, focus request, navigation event) use a `Channel`/`Flow` of a sealed `UiEffect` type, not state that can replay after a configuration change.
- **The ViewModel/state holder calls `:diary` services and pure `:core:domain` functions for every saved or analytic number.** The UI owns only parsing of text input, transient state, and formatting. No calculator, plausibility range, unit conversion, or storage rule is reimplemented in a composable or state holder.
- Constructor-inject use-cases and ports (`GlucoseEntryService`, `ObserveGlucoseReadingsUseCase`, `Clock`, `IdGenerator`, `Logger`, `DisplayUnit`, `LocalDateTimeConverter`). No service locator, no `GlobalScope`, no `System.currentTimeMillis()`, no `TimeZone.getDefault()`, and no Android `Context`/`Resources` in a state holder.
- Create one `TraceId` per user action via `IdGenerator` before entering the use-case; carry it through the operation. Log failures only through the `Logger` port with a fixed event code and `RedactedError.from(throwable)`. Never log glucose values, doses, meal text, times, or other health data.

## 3. Localization and unit-formatting checklist

- All user-facing copy lives in `en` (`res/values/strings.xml`) and `ru` (`res/values-ru/strings.xml`) string resources, including accessibility labels, dialog buttons, errors, and empty/loading states. Zero hardcoded user-facing strings, zero string concatenation for sentences, and `<plurals>` for counts.
- All glucose values, ranges, and limits are rendered through the `DisplayUnit` formatter defined by the `:ui-core` module spec ([T10.5](../docs/tasks/C10/T10.5-spec-ui-core-module.md)); never hardcode `18.0182`, `30`, `500`, or a rounding rule in UI code.
- Dates and times are formatted from `EventTime` and its stored UTC offset with a locale-aware formatter. Never use the device's current timezone to render a stored instant. An edited local date and time is converted to `EventTime` only through the injected `LocalDateTimeConverter` (interface and `DeviceZoneLocalDateTimeConverter` implementation in `com.ddiary.ui.time`, built by T10.1); the state holder never calls `ZoneId.systemDefault()`.
- `AppLocale.SystemDefault` follows the Android system locale in EP01; `AppLocale.Explicit` is resolved by the platform locale layer in EP02. Do not hardcode `en`, `ru`, a decimal separator, or a date pattern.
- A new key is added to both locales in the same change. Reviewers reject a screen whose spec string table and resources disagree.

## 4. Accessibility baseline

- Every interactive element has a target of at least **48 dp**, including icon buttons, pickers, dialog actions, and retry actions.
- Every non-text control and status indicator has a content description. Visible text does not need a duplicate description.
- Support dynamic font scaling (check at `fontScale >= 1.5` and 2.0): no fixed text heights, no clipped labels, and lists grow with their content.
- Status and error cues are **never color alone**: pair color with text, an icon, or a shape. The out-of-range reading marker is a neutral text label, not red/alarm styling and not a medical interpretation.
- Use semantic headings, a logical focus order, and `liveRegion` for inline errors and save confirmations. Announce progress and results to TalkBack without moving focus unexpectedly.
- Keep contrast at WCAG AA or better for text and essential icons in light and dark themes.

## 5. Pure Level A extension slots for `:app-full`

- `:ui-core` may expose generic Level A extension slots (for example a chart overlay or screen header) that accept immutable Level A render data and default to a no-op. They never import Level B/F types, read B/F data, or branch on edition.
- `:app-full` maps its Level B/F data into the generic slot data and composes the extra content. `:app-store` passes the defaults. There is no runtime feature detection.
- Slots may not query repositories; the caller supplies all render data. A slot that would need B/F logic belongs in `:app-full`, not here.
- A Level F history-event slot stays out of scope until [architecture 7.4](../docs/architecture.md#7-open-questions) is resolved.

## Verification and review

- `node scripts/check.js` must pass, including `checkModuleDependencies`, `:arch-test` import/placement rules, `detektAll`, and JVM tests. Because this is an Android library, the relevant tasks are `:ui-core:testDebugUnitTest` and `:ui-core:assembleDebug`; `testDebugUnitTest` and the `com.android.library` detekt hook became global in T06.10, so T10.1 added only `:ui-core:assembleDebug` to `scripts/check.js` (see [docs/specs/0006-ui-core.md](../docs/specs/0006-ui-core.md)).
- Screen logic is tested through the state holder on the JVM with fake `:diary` ports and a test `CoroutineScope`/dispatcher; no Compose UI test library is approved for EP01 ([journal D55](../docs/journal.md)).
- For each screen, review: approved spec, every state and string key, `DisplayUnit` formatting, 48 dp/content descriptions/font scaling, neutral out-of-range treatment, one `TraceId` per save, and zero Level B/F or `:core:data` dependencies.
