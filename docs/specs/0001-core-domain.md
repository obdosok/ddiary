# Module Spec: `:core:domain` — Glucose Plausibility Classification

Level A KMP domain module (`com.ddiary.domain`). See [docs/spec.md Section 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a) and [docs/architecture.md Sections 3.1–3.2](../architecture.md#31-core-domain-types-coredomain).

## Why
- Readings outside the physiological range are kept in storage for auditability, but must be hidden from the chart, analytics, and forecast so corrupted sensor/source values cannot distort curves or models.
- Sensor-flagged `LO` / `HI` readings are stored and rendered as distinct markers (`LO` can indicate severe hypoglycemia and must never be silently dropped or merged into `IMPLAUSIBLE`).

## Public Types & Entrypoint
- `enum class GlucoseSourceFlag { LO, HI }` — optional out-of-range flag reported by a source.
- `data class RawGlucoseReading(val mgDl: Double, val sourceFlag: GlucoseSourceFlag? = null)` — represents any raw source value in `mg/dL`, including values that `GlucoseValue` rejects (`<= 0`, `NaN`, `±Infinity`, or absurd numbers like `900.0`).
- `enum class GlucosePlausibilityStatus { OK, IMPLAUSIBLE, LO, HI }` — classification result.
- `fun classifyGlucosePlausibility(reading: RawGlucoseReading): GlucosePlausibilityStatus` — pure classification function.

## Classification Rules
1. If `reading.sourceFlag == LO` → `LO`; if `reading.sourceFlag == HI` → `HI` (takes precedence regardless of raw `mgDl`).
2. Otherwise, if `reading.mgDl` is finite and within `30.0..500.0` mg/dL inclusive → `OK`.
3. Anything else (`< 30.0`, `> 500.0`, `0.0`, negative, `NaN`, `±Infinity`) → `IMPLAUSIBLE`.

## GlucoseValue
- Canonical `mg/dL` is stored without rounding: `GlucoseValue.fromMmolL(value)` stores the exact product `value * MG_DL_PER_MMOL_L` (`18.0182`).
- `mmolL` is a display value derived from canonical `mg/dL` and rounded to `0.1` using `kotlin.math.round` (half-to-even).
- **Display-roundtrip invariant:** for any finite `mmol/L` value `x` in `1.6..27.8`, `GlucoseValue.fromMmolL(x).mmolL == round(x * 10.0) / 10.0`.

## ApiKey
- Plain `class ApiKey(val value: String)` in `com.ddiary.domain` representing a user-supplied BYO provider API key.
- Validation in `init`: rejects blank strings, any whitespace character (`c.isWhitespace()`), or any ASCII control character (`c.code < 0x20 || c.code == 0x7F`) by throwing `IllegalArgumentException` with a static message that **never** includes `value`.
- `toString()` always returns `"ApiKey(***)"` so accidental logging or string interpolation never leaks the secret.
- Implements value-based `equals` and `hashCode` on `value` (not a `data class`, to prevent generated `toString()`/`componentN()` leakage).

## Constraints
- Classification is deterministic, side-effect-free, and **never throws** for any `Double` or flag combination.
- Existing `Macronutrients` contract remains unchanged.

## Out of Scope
- Persistence/storage, deduplication, UI/chart rendering, `EventTime`, and `SourceId`.
