# Module Spec: `:core:domain` — Core Domain Types & Ports

Level A KMP domain module (`com.ddiary.domain`). See [docs/spec.md Sections 2.2, 3.1–3.3, 5.1, 8.3](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a) and [docs/architecture.md Sections 3.1–3.3](../architecture.md#31-core-domain-types-coredomain).

## Why
- Provide explicit, strongly typed T1D domain primitives with zero platform dependencies so unit, timezone, dose, and provenance bugs are prevented at compile time and verified by fast JVM tests.
- Keep readings outside the physiological range auditable while preventing corrupted sensor values from distorting charts, analytics, or models.
- Define platform-agnostic core ports (`PullSource`, `PushSource`, `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator`) so downstream KMP and Android adapters stay decoupled.

## Domain Concepts

Machine-readable ownership registry for canonical domain types (enforced by `:arch-test` Konsist and `scripts/docs-check.js`). A public type matching a concept's pattern may only live in the owning module; module specs under `docs/specs/` outside the owning module must link the owning task when referencing a concept's type definition.

| Concept | Owning module | Owning task | Type-name patterns |
| :--- | :--- | :--- | :--- |
| `GlucoseValue` | `:core:domain` | [T01.3](../tasks/C01/T01.3-fix-glucose-value-mmol-rounding.md) | `GlucoseValue` |
| `GlucosePlausibility` | `:core:domain` | [T01.2](../tasks/C01/T01.2-glucose-plausibility-classification.md) | `GlucoseSourceFlag`, `RawGlucoseReading`, `GlucosePlausibilityStatus` |
| `Macronutrients` | `:core:domain` | [T01.1](../tasks/C01/T01.1-rename-shared-to-core-domain.md) | `Macronutrients` |
| `ApiKey` | `:core:common` | [T01.8](../tasks/C01/T01.8-api-key-value-type.md) | `ApiKey` |
| `AppLocale` | `:core:common` | [T05.5](../tasks/C05/T05.5-llm-meal-analysis-adapter.md) | `AppLocale` |
| `EventTime` | `:core:domain` | [T01.4](../tasks/C01/T01.4-add-event-time.md) | `EventTime` |
| `SourceId` | `:core:domain` | [T01.5](../tasks/C01/T01.5-add-source-id.md) | `SourceId` |
| `NaturalUnit` | `:core:domain` | [T01.6](../tasks/C01/T01.6-composite-meal-and-portion-scaling.md) | `*Unit` (enum), `NaturalUnit` |
| `MealTexture` | `:core:domain` | [T01.19](../tasks/C01/T01.19-meal-domain-for-the-manual-meal-form.md) | `MealTexture` |
| `MacroSource` | `:core:domain` | [T01.19](../tasks/C01/T01.19-meal-domain-for-the-manual-meal-form.md) | `MacroSource` |
| `MealDuration` | `:core:domain` | [T01.19](../tasks/C01/T01.19-meal-domain-for-the-manual-meal-form.md) | `MealDuration` |
| `MealComponent` | `:core:domain` | [T01.6](../tasks/C01/T01.6-composite-meal-and-portion-scaling.md) | `*Component` (holds `Macronutrients`) |
| `MealDraft` | `:core:domain` | [T01.6](../tasks/C01/T01.6-composite-meal-and-portion-scaling.md) | `MealDraft` |
| `MealRecord` | `:core:domain` | [T01.18](../tasks/C01/T01.18-meal-record-domain-type.md) | `MealRecord` |
| `CarbsSource` | `:core:domain` | [T01.18](../tasks/C01/T01.18-meal-record-domain-type.md) | `CarbsSource` |
| `FoodDefaultsSource` | `:core:domain` | [T05.9](../tasks/C05/T05.9-refactor-meal-ai-onto-core-domain-meal-types.md) | `FoodDefaultsSource`, `EmptyFoodDefaultsSource` |
| `FoodDefaultItem` | `:core:domain` | [T05.9](../tasks/C05/T05.9-refactor-meal-ai-onto-core-domain-meal-types.md) | `FoodDefaultItem` |
| `PortionConversion` | `:core:domain` | [T05.9](../tasks/C05/T05.9-refactor-meal-ai-onto-core-domain-meal-types.md) | `PortionConversion` |
| `PullSource` | `:core:domain` | [T01.7](../tasks/C01/T01.7-core-port-interfaces.md) | `PullSource`, `PullBatch`, `PullResult`, `SourceEvent` |
| `GlucoseSourceEvent` | `:core:domain` | [T01.7](../tasks/C01/T01.7-core-port-interfaces.md) | `GlucoseSourceEvent` |
| `InsulinSourceEvent` | `:core:domain` | [T01.7](../tasks/C01/T01.7-core-port-interfaces.md) | `InsulinSourceEvent`, `InsulinKind` |
| `MealSourceEvent` | `:core:domain` | [T01.7](../tasks/C01/T01.7-core-port-interfaces.md) | `MealSourceEvent` |
| `ActivitySample` | `:core:domain` | [T01.40](../tasks/C01/T01.40-activity-domain-types.md) | `ActivitySample`, `ActivityMetric` |
| `ActivitySession` | `:core:domain` | [T01.40](../tasks/C01/T01.40-activity-domain-types.md) | `ActivitySession`, `ActivityType`, `ActivityIntensity` |
| `ActivitySourceEvent` | `:core:domain` | [T01.40](../tasks/C01/T01.40-activity-domain-types.md) | `ActivitySourceEvent` |
| `SleepSession` | `:core:domain` | [T01.41](../tasks/C01/T01.41-sleep-domain-types.md) | `SleepSession`, `SleepStage`, `SleepStageSpan` |
| `SleepSourceEvent` | `:core:domain` | [T01.41](../tasks/C01/T01.41-sleep-domain-types.md) | `SleepSourceEvent` |
| `PushSource` | `:core:domain` | [T06.5](../tasks/C06/T06.5-ingest-xdrip-adapter.md) | `PushSource` |
| `SecureSecretStore` | `:core:common` | [T06.2](../tasks/C06/T06.2-platform-keystore-adapter.md) | `SecureSecretStore` |
| `InjectionSite` | `:core:domain` | [T01.9](../tasks/C01/T01.9-add-injection-site.md) | `InjectionSite` |
| `InjectionSide` | `:core:domain` | [T01.9](../tasks/C01/T01.9-add-injection-site.md) | `InjectionSide` |
| `InsulinUnits` | `:core:domain` | [T01.10](../tasks/C01/T01.10-add-insulin-units.md) | `InsulinUnits` |
| `InsulinCatalogEntry` | `:core:domain` | [T04.18](../tasks/C04/T04.18-insulin-catalog-storage-and-defaults.md) | `InsulinCatalogEntry`, `InsulinCategory` |
| `DisplayUnit` | `:core:domain` | [T01.11](../tasks/C01/T01.11-add-display-unit-locale-and-domain-error.md) | `DisplayUnit` |
| `DomainError` | `:core:domain` | [T01.11](../tasks/C01/T01.11-add-display-unit-locale-and-domain-error.md) | `DomainError` |
| `Clock` | `:core:common` | [T01.12](../tasks/C01/T01.12-add-clock-and-id-generator-ports.md) | `Clock`, `LocalOffsetResolver` |
| `IdGenerator` | `:core:common` | [T01.12](../tasks/C01/T01.12-add-clock-and-id-generator-ports.md) | `IdGenerator` |
| `Logger` | `:core:common` | [T01.16](../tasks/C01/T01.16-logger-port-and-log-record.md) | `Logger`, `LogRecord`, `RedactedError`, `LogEventCode`, `Severity` |
| `TraceId` | `:core:common` | [T01.16](../tasks/C01/T01.16-logger-port-and-log-record.md) | `TraceId` |
| `LlmClient` | `:llm` | [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md) | `LlmClient`, `Llm*`, `LlmTransportException` |
| `DosingAdviceGuardrail` | `:llm` | [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md) | `DosingAdviceGuardrail` |
| `UntrustedText` | `:llm` | [T05.11](../tasks/C05/T05.11-meal-analysis-hardening.md) | `UntrustedText` |

> **Code-move ownership updates ([ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md), Accepted):** technical utilities (`ApiKey`, `AppLocale`, `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator`) are now registered under `:core:common` (`T01.13`, `T06.2`, `T01.12`), generic LLM types (`LlmClient`, `Llm*`, `LlmTransportException`, `DosingAdviceGuardrail`) are now registered under `:llm` (`T05.10`), `DomainError` stays in `:core:domain` root package (`com.ddiary.domain`), and meal-domain types (`MealDraft`, `FoodDefaultItem`, `PortionConversion`, alongside already-registered `NaturalUnit`, `MealComponent`, `FoodDefaultsSource`) are owned by `:core:domain` (`com.ddiary.domain.meal`; `T01.6`, `T03.12`, `T05.9`), with `MealRecord` and `CarbsSource` added there in `T01.18`. All of these code moves have landed.

**Subpackage isolation (T02.27).** `:core:domain` is organized by subpackage (`com.ddiary.domain.glucose`, `.insulin`, `.meal`, and any future one). A subpackage must not import another subpackage; a type used by two subpackages lives in the `com.ddiary.domain` root package (enforced by `:arch-test` `DomainSubpackageIsolationTest`, which discovers subpackages from the sources). Subpackages stay in one module until a consumer must not see one of them (for example an edition or adapter that may not see meal types); that, not size, is the trigger to split a subpackage into its own Gradle module.

## Public Types & Entrypoints (`com.ddiary.domain.*`, `com.ddiary.common`)

### Glucose & Plausibility (`com.ddiary.domain.glucose`) *(implemented in T01.2, T01.3; moved in T01.13; manual-reading rule in T01.14)*
- `GlucoseValue` — canonical `mg/dL` stored without rounding: `GlucoseValue.fromMmolL(value)` stores the exact product `value * MG_DL_PER_MMOL_L` (`18.0182`). `mmolL` is a display value derived from canonical `mg/dL` and rounded to `0.1` using `kotlin.math.round` (half-to-even).
  - **Display-roundtrip invariant:** for any finite `mmol/L` value `x` in `1.6..27.8`, `GlucoseValue.fromMmolL(x).mmolL == round(x * 10.0) / 10.0`.
- `enum class GlucoseSourceFlag { LO, HI }` — optional out-of-range flag reported by a source.
- `data class RawGlucoseReading(val mgDl: Double, val source: SourceId, val sourceFlag: GlucoseSourceFlag? = null)` (`source` has no default) — represents any raw source value in `mg/dL`, including values that `GlucoseValue` rejects (`<= 0`, `NaN`, `±Infinity`).
- `enum class GlucosePlausibilityStatus { OK, OUT_OF_RANGE, IMPLAUSIBLE, LO, HI }` — classification result.
- `fun classifyGlucosePlausibility(reading: RawGlucoseReading): GlucosePlausibilityStatus` — pure, deterministic, never throws:
  1. If `reading.sourceFlag == LO` → `LO`; if `reading.sourceFlag == HI` → `HI` (takes precedence over the raw value's range regardless of `mgDl`).
  2. Otherwise, if `reading.mgDl` is finite and within `30.0..500.0` mg/dL inclusive → `OK`.
  3. Otherwise, if `reading.source == SourceId.MANUAL` and `reading.mgDl` is finite and `> 0` → `OUT_OF_RANGE` ([spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a)).
  4. Anything else → `IMPLAUSIBLE`.
- A `NaN`, `±Infinity`, or non-positive raw value is invalid input for **every** source because a canonical `GlucoseValue` cannot represent it: `GlucoseEntryService` rejects it on manual/edit entry before classification and never stores it, and on the batch import path skips and counts it (`skippedInvalid`) without failing the batch; it is never stored either way, so on the write path `LO`/`HI` precedence only ever applies to representable raw values.
- `MIN_PLAUSIBLE_MG_DL` (`30.0`) and `MAX_PLAUSIBLE_MG_DL` (`500.0`) — public bounds in `com.ddiary.domain.glucose` consumed by `classifyGlucosePlausibility` and, through `:ui-core` formatting, by the displayed out-of-range range, so classification and display cannot diverge (T01.17).

### Secrets (`ApiKey`, `com.ddiary.common`) *(implemented in T01.8; moved in T01.13)*
- Plain `class ApiKey(val value: String)` representing a user-supplied BYO provider API key.
- Validation in `init`: rejects blank strings, any whitespace character (`c.isWhitespace()`), or any ASCII control character (`c.code < 0x20 || c.code == 0x7F`) by throwing `IllegalArgumentException` with a static message that **never** includes `value`.
- `toString()` always returns `"ApiKey(***)"` so accidental logging or string interpolation never leaks the secret.
- Value-based `equals` and `hashCode` on `value` (not a `data class`, to prevent generated `toString()`/`componentN()` leakage).

### Time & Provenance (`EventTime`, `SourceId`, `com.ddiary.domain`) *(T01.4, T01.5)*
- `EventTime(val utcEpochMs: Long, val utcOffsetSeconds: Int)` — exact UTC epoch milliseconds plus local UTC offset in seconds (valid range `-64800..64800`, i.e., `±18h`; rejects out-of-range offsets). Derives local time-of-day (hour, minute, second, local date) deterministically from `utcEpochMs + utcOffsetSeconds * 1000L` without consulting the device system timezone, exposed as `localEpochDay`, `localSecondOfDay`, `hour`, `minute`, and `second`.
- `SourceId(val value: String)` — extensible value type (not an `enum`) that rejects blank or untrimmed values, with companion constants for known sources and fixed persisted values: `MANUAL` (`"manual"`), `LOCAL_COMPANION` (`"local_companion"`), `HEALTH_CONNECT` (`"health_connect"`), `NIGHTSCOUT` (`"nightscout"`), `XDRIP` (`"xdrip"`), `NFC_PEN` (`"nfc"`), `CGM_DIRECT` (`"cgm_direct"`). New sources can be represented without editing `:core:domain`.

### Insulin (`InjectionSite`, `InjectionSide`, `InsulinUnits`, `InsulinCatalogEntry`, `AirShotWindow`, `PenDoseReading`, `PenScan`) *(T01.9, T01.10, T04.18, T04.3, T04.2)*
- `InjectionSite(val value: String)` — non-blank extensible value type (not a closed `enum`, patterned after `SourceId`) with built-in constants `ABDOMEN` (`"abdomen"`), `ARM` (`"arm"`), `THIGH` (`"thigh"`), allowing custom sites and lipodystrophy zones without editing `:core:domain`. Optional (`InjectionSite?`) on insulin records.
- `enum class InjectionSide { LEFT, RIGHT }` — optional side stored as its own field next to the site ([spec 3.1.1](../spec.md#311-record-fields-level-a), [D118](../journal.md)); `null` when unknown.
- `InsulinUnits(val units: Double)` — finite, non-negative insulin dose in units (`units.isFinite() && units >= 0.0`); rejects negative, `NaN`, or `±Infinity` with an `IllegalArgumentException` whose static message never includes the dose.
- `enum class InsulinCategory { BOLUS, BASAL }` and `InsulinCatalogEntry(val id: String, val name: String, val category: InsulinCategory, val onset: String?, val peak: String?, val totalDuration: String?, val isBuiltIn: Boolean)` — one catalog insulin with its category and the timings stated in [spec 5.2](../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f); timings keep the spec wording verbatim (for example `"~5 min"`, `"30–90 min"`, `"3–5 h"`) and are `null` where the spec states no value; rejects blank `id` or `name`. `:diary` lists these through `InsulinCatalogRepository` and `:core:data` persists them (T04.18).
- `AirShotWindow(val minutes: Int)` — the air-shot detection window: only 1, 2, 3, or 5 minutes (any other value is rejected at construction with a static message); `AirShotWindow.DEFAULT` is 2 minutes and `fromMinutes(minutes: Int): AirShotWindow?` returns `null` outside the allowed values ([spec 3.1.3](../spec.md#313-air-shot--priming-handling-level-a--data-hygiene), [0004-diary.md section 3](0004-diary.md#3-automatic-air-shot-detection-level-a-data-hygiene); T04.3).
- `PenDoseReading(val relativeSeconds: Long, val units: InsulinUnits, val eventTime: EventTime)` — one dose entry of an NFC smart-pen read: the pen's own relative counter, the dispensed units, and the instant mapped onto the phone's clock ([0004-diary.md section 2](0004-diary.md#2-nfc-smart-pen-import-penscanimporterimportpenscan-nfc-smart-pen-epic); T04.2).
- `PenScan(val model: String, val serial: String, val readings: List<PenDoseReading>)` — one completed NFC read of a smart pen, emitted by `:platform:nfc-pen` and imported by `PenScanImporter` ([0004-diary.md section 2](0004-diary.md#2-nfc-smart-pen-import-penscanimporterimportpenscan-nfc-smart-pen-epic); T04.2).
- `detectAirShots(readings: List<PenDoseReading>, window: AirShotWindow): List<Boolean>` — pure air-shot rule: within one pen's readings ordered by time, a reading of at most 2.0 U followed by a larger reading within `window` is an air shot, and so is every reading of at most 2.0 U in a chain ending in such a larger reading within `window` of each next one; the last reading is never an air shot; flags follow the input order ([0004-diary.md section 3](0004-diary.md#3-automatic-air-shot-detection-level-a-data-hygiene); T04.3).

### Nutrition & Composite Meals (`com.ddiary.domain.meal`) *(implemented in T01.6, T01.18, T01.19)*
- `Macronutrients(val carbsGrams: Double, val proteinGrams: Double, val fatGrams: Double)` (moved from `com.ddiary.domain` in T01.6): deterministic calorie formula `kcal = carbs * 4 + protein * 4 + fat * 9`; rejects negative or non-finite values.
- `const val GRAMS_TOLERANCE: Double = 1e-6` — shared floating-point tolerance (grams) for macronutrient-vs-weight physical invariant checks.
- `enum class MealTexture(val code: String)` — `LIQUID("liquid")`, `SOFT("soft")`, `SOLID("solid")`; `fromCode(code: String): MealTexture?` trims and lower-cases, returning `null` for unknown codes. On a component `null` means unknown, never a default. Texture is the state the food reaches the stomach in, not how it looks in the hand: a chewed apple and cooked buckwheat are `SOFT`, a dextrose tablet is `LIQUID` (owner, [D401](../journal.md); used by the meal absorption policy, [spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only)). An optional sugars share of a component's carbohydrate (0–1, free sugars over total carbs; not set means unknown) joins it in T08.29, filled only from a cited source.
- `enum class MacroSource(val code: String)` — where a component's macros first came from: `MANUAL("manual")`, `HISTORY("history")`, `LIBRARY("library")`, `BARCODE("barcode")`, `LLM("llm")`, `LABEL("label")`; `fromCode(code: String): MacroSource?` trims and lower-cases, returning `null` for unknown codes.
- `enum class MealDuration(val minutes: Int)` — how long a meal lasted: `AT_ONCE(0)`, `ABOUT_15(15)`, `ABOUT_30(30)`, `OVER_45(45)`; `fromMinutes(minutes: Int): MealDuration?` returns `null` for unknown values.
- `NaturalUnit` — open `@JvmInline value class NaturalUnit(val code: String)` (like `SourceId`): `code` is trimmed and non-blank; built-ins `G` (`g`), `ML` (`ml`), `PIECE` (`piece`), `SLICE` (`slice`), `PORTION` (`portion`), `CUP` (`cup`), `BOWL` (`bowl`), `TSP` (`tsp`), `TBSP` (`tbsp`) are normalized to lower case at construction and compare case-insensitively; any other code is a user unit kept as typed but trimmed (for example `"handful"`), so storage never fails on an unknown code ([spec 3.2](../spec.md#32-meals-level-a)). Exposes `isBuiltIn: Boolean` and `fromCode(code: String): NaturalUnit`, which returns a built-in or user unit for any non-blank code. The `:meal-ai` schema keeps the closed list of built-in codes for the LLM.
- `MealComponent(val name: String, val naturalUnit: NaturalUnit, val unitCount: Double, val macrosPerUnit: Macronutrients, val gramsPerUnit: Double? = null, val texture: MealTexture? = null, val isDish: Boolean = false, val macroSource: MacroSource? = null)` — enforces construction-time physical invariants: non-blank `name`, finite positive `unitCount`, null or finite positive `gramsPerUnit`, `carbs + protein + fat <= gramsPerUnit + GRAMS_TOLERANCE` when `gramsPerUnit != null`, and `carbs + protein + fat <= 1.0 + GRAMS_TOLERANCE` when `naturalUnit == NaturalUnit.G` (both with and without `gramsPerUnit`; `ML` allows `> 1.0 g/ml`). Per-100 g values are a conversion through `gramsPerUnit` (always available for `G`), not a stored form. Exposes `totalMacros: Macronutrients` (with deterministic `kcal`) and `scale(factor: Double): MealComponent` (`factor` finite and `> 0`, scaling `unitCount` proportionally while keeping `macrosPerUnit`, `gramsPerUnit`, and the optional metadata).
- `MealDraft(val name: String? = null, val components: List<MealComponent>, val notes: String = "", val portionFactor: Double = 1.0, val duration: MealDuration? = null)` — editable meal draft shared by manual entry and AI. Allows an empty `components` list while a draft is under construction (LLM-output non-empty check stays in `:meal-ai`; save-time validation belongs to `MealEntryService`). `portionFactor` is finite and `> 0`; components stay unscaled and `totalMacros: Macronutrients` (zero macros when empty; sum of component `totalMacros` multiplied by `portionFactor` otherwise, deterministic `kcal`) reflects what was eaten. `scale(factor: Double): MealDraft` (`factor` finite and `> 0`) scales each component proportionally while preserving metadata.
- `interface FoodDefaultsSource` — read-only port with `lookup(query: String): List<FoodDefaultItem>` and `findPortionConversion(food: String, unit: NaturalUnit): PortionConversion?`; exposes zero diary, glucose, or PII data. `object EmptyFoodDefaultsSource` is the no-data implementation.
- `FoodDefaultItem(name, naturalUnit, unitGrams, carbsPerUnitGrams, proteinPerUnitGrams, fatPerUnitGrams, source, texture = null, smallGrams = null, largeGrams = null, nameRu = null)` and `PortionConversion(food, unit, gramsPerUnit, source)` — sourced food-default and conversion records returned by the port. Optional `texture` and optional `smallGrams` / `largeGrams` per unit are filled only where the source gives them ([D119](../journal.md)); `nameRu` is the Russian name used by search.
- `enum class CarbsSource(val code: String)` — where source-reported carbs came from: `MANUAL("manual")`, `PRESET("preset")`, `LLM("llm")`, `ANCHOR("anchor")`; `fromCode(code: String): CarbsSource?` trims, lower-cases, round-trips the four codes, and returns `null` for unknown codes such as `"portion-scaled"` (stored as not recorded while keeping the grams).
- `MealRecord(val text: String, val components: List<MealComponent>, val reportedCarbsGrams: Double? = null, val reportedProteinGrams: Double? = null, val reportedFatGrams: Double? = null, val carbsSource: CarbsSource? = null, val analysis: String? = null, val source: SourceId = SourceId.MANUAL, val portionFactor: Double = 1.0, val duration: MealDuration? = null)` — stored meal record for manual and imported meals. `source == SourceId.MANUAL` (manual) requires at least one component or a non-blank `text` (a title-only meal saved with "Save without parsing" has no components and unknown carbs and kcal, [D182](../journal.md)); an imported meal may have zero components with or without reported grams (never fabricating `0 g`). `reportedCarbsGrams`, `reportedProteinGrams`, and `reportedFatGrams` are each null or finite and non-negative, and `carbsSource` still requires `reportedCarbsGrams`; `portionFactor` is finite and `> 0`. Components are kept unscaled; `totalMacros` is always computed from `components` multiplied by `portionFactor`, never stored. `carbsGrams: Double?` returns the source-reported value when present (never multiplied), the scaled component total when components exist, and `null` (never `0 g`) for a meal with no components and no reported carbs (an imported meal, or a manual title-only meal). `kcal: Double?` is computed from the reported grams (`carbs * 4 + protein * 4 + fat * 9`, never multiplied) when carbs, protein, and fat are all reported, else from scaled `components` when present, otherwise `null` (D147, [D152](../journal.md)). `analysis` is opaque text keeping absent (`null`) apart from empty (`""`); `text` is preserved verbatim.

### Cross-Cutting KMP Foundations (`com.ddiary.common` / `com.ddiary.domain`) *(T01.11, T01.12; `AppLocale` implemented in T05.5, moved in T01.13)*
- `enum class DisplayUnit { MG_DL, MMOL_L }` (`com.ddiary.domain.glucose`) — global display unit preference ([spec 5.1](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b)).
- `AppLocale` — sealed hierarchy (`SystemDefault`, `Explicit(val languageTag: String)` with non-blank validation) for UI and `:meal-ai` prompt localization ([spec 8.3](../spec.md#83-multilingual-localization-level-a)).
- `DomainError` (root package) — sealed class extending `Exception` for typed domain/port failures with seven subtypes (validation, not-found, duplicate, storage, network, unauthorized, unavailable) and static messages:
  - validation carries a field identifier (`DomainError.Field`: `GLUCOSE_VALUE`, `EVENT_TIME`, `OUT_OF_RANGE_CONFIRMATION`, `INSULIN_UNITS`, `INSULIN_ID`, `INJECTION_SIDE`, `AIR_SHOT`, `MEAL_COMPONENTS`, `PORTION_FACTOR`, `MEAL_SOURCE`, `ACTIVITY_DURATION`, `ACTIVITY_NOTE`, `ACTIVITY_SOURCE`; never the value), so the UI can tell bad value, bad time, unconfirmed out-of-range, invalid insulin input, empty meal components, bad portion factor, a non-editable imported meal, a bad activity duration or note, and an edit of an imported activity session apart;
  - storage, network, and unavailable keep the original exception as `cause`, so the stack trace is preserved;
  - `message` and `toString()` never include the cause's message, any value, health data, or secrets.
- `interface Clock { fun nowUtcEpochMs(): Long; fun currentUtcOffsetSeconds(): Int }`, `interface LocalOffsetResolver { fun offsetSecondsAt(utcEpochMs: Long): Int }`, and `interface IdGenerator { fun nextId(): String }` — **pure interfaces only** in `:core:common`. `LocalOffsetResolver` is intentionally separate from `Clock` so UTC-only external sources (such as `:ingest:local-events`, [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md)) can resolve historical local offsets for `occurred_at` without mixing timezone-database lookup into `Clock`. No system clock (`System.currentTimeMillis()`, `Clock.System`), system timezone lookup, or platform UUID implementation may live in `:core:common` or `:core:domain` (enforced by `:arch-test` Konsist rules).

### Core Port Interfaces (`com.ddiary.domain`) *(T01.7)*
- `interface SourceEvent` — provenance shared by every source-neutral pull event: `source: SourceId`, `externalId: String`, optional `sourceRevision: Long?`, `eventTime: EventTime`, and `isDeleted: Boolean`.
- `data class PullBatch<C>(val events: List<SourceEvent>, val nextCursor: C?, val hasMore: Boolean, val skipped: Int = 0)` — one page of events, the cursor to continue from, whether more pages follow, and how many per-event problems were skipped while mapping the page (never the values).
- `sealed interface PullResult<out C>` — `Page(batch: PullBatch<C>)` for a page, or `NewSourceInstallation` when the pinned source installation changed (carries no cursor); source failures throw a typed `DomainError` without a cursor.
- `interface PullSource<C>` — `suspend fun fetchSince(cursor: C?): PullResult<C>`; adapters convert their protocol into source-neutral events and never expose JSON or HTTP types.
- Per-entity events live in their entity subpackages (`GlucoseSourceEvent` in `com.ddiary.domain.glucose`, `InsulinSourceEvent` in `com.ddiary.domain.insulin`, `MealSourceEvent` in `com.ddiary.domain.meal`): each is a sealed interface with an `Active` variant carrying the medical payload and a `Deleted` variant carrying only provenance and `EventTime` (no medical fields and no fake zeros), with `isDeleted` false/true respectively.
  - `GlucoseSourceEvent.Active` carries canonical raw `mgDl: Double` and optional `sourceChannel: String?`.
  - `InsulinSourceEvent.Active` carries `units: InsulinUnits`, `kind: InsulinKind` (`BOLUS`, `BASAL`, `PRIME`), and `product: String`.
  - `MealSourceEvent.Active` carries verbatim `text: String`, optional `reportedCarbsGrams: Double?` with `carbsSource: CarbsSource?`, optional opaque `analysis: String?` (absent `null` vs empty `""`, never parsed), and optional `reportedProteinGrams: Double?` / `reportedFatGrams: Double?` (source-reported whole-meal grams, absent `null`; [D147](../journal.md), [T06.8](../tasks/C06/T06.8-ingest-local-events-adapter.md)).
- `PushSource` and `SecureSecretStore` are not part of T01.7; they move to their first users ([T06.5](../tasks/C06/T06.5-ingest-xdrip-adapter.md) / [T06.6](../tasks/C06/T06.6-platform-nfc-pen-adapter.md) and [T06.2](../tasks/C06/T06.2-platform-keystore-adapter.md)).

### Logging Foundation (`com.ddiary.common`) *(T01.16; [ADR 0008](../adr/0008-error-logging-foundation.md))*
- `interface Logger` — the single logging port all logging goes through; takes a `LogRecord` and requires an explicit `TraceId` (Option A propagation; [ADR 0008 Decision 3](../adr/0008-error-logging-foundation.md)). No free-text message field exists by construction.
- `TraceId` — value type created once per entry point (user action, source batch/sync, LLM call) via `IdGenerator` and carried through every layer of that operation.
- `LogRecord` — fixed redaction-safe fields only: `trace_id`, timestamp, severity, event code, an optional `RedactedError`, and `repeatCount` (default 1); never glucose values, doses, pen reads, sensor values, meal text, LLM request/response bodies, API keys, or tokens.
- `RedactedError` — holds the exception type name (fully-qualified) and the redacted stack trace; the constructor is private, so the only way to build one is `RedactedError.from(throwable)`, which applies the redaction helper internally — no caller can ever construct one from a raw string ([ADR 0008 Decisions 4 and 5](../adr/0008-error-logging-foundation.md), journal D94). `LogRecord.error` is `null` for an expected state logged without an exception.
- `LogEventCode` — extensible lowercase dotted `component.event` value type (the `SourceId` pattern, no central enum; taxonomy in [ADR 0008 Decision 6](../adr/0008-error-logging-foundation.md)).
- `enum class Severity { DEBUG, INFO, WARN, ERROR }` — separates expected states (`INFO`/`WARN`, e.g. sensor signal loss) from real failures (`ERROR`).
- Redaction helper — pure function in `:core:common` rendering the cause chain as exception type names + stack frames only, replacing every cause message with a fixed `[redacted]` token; a line is kept as an exception header only when it is the first line of the trace or carries a `Caused by:`/`Suppressed:` prefix, and every other non-frame line is dropped ([journal D93](../journal.md); [ADR 0008 Decision 5](../adr/0008-error-logging-foundation.md); adapters only ever receive the pre-redacted string).

## Constraints
- Level A KMP module (`commonMain` / `jvm()` target) with zero Android dependencies and zero dependencies on Level B or Level F modules.
- No system clock calls, no file/network I/O, and no logging of health data or secrets.
- Deterministic, side-effect-free math for glucose plausibility, `GlucoseValue`, `EventTime`, and `Macronutrients`.

## Out of Scope
- SQLDelight persistence and deduplication (`:core:data`, [0003-core-data.md](0003-core-data.md)).
- Diary workflows, air-shot detection, and basal reminders (`:diary`, [0004-diary.md](0004-diary.md)).
- UI rendering, string resource tables, and platform adapters (`:ui-core`, `:ingest:*`, `:platform:*`).
