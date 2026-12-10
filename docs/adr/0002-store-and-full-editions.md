# ADR 0002: Store and Full Editions via Gradle Modules

## Status
Accepted (2026-12-09)

## Based on research
- [Research 0002: Store Editions & EU MDR / App Store Boundaries (R6)](../research/0002-store-editions-mdr.md)

## Context
Google Play Health policies and Apple App Store Guideline 1.4.1 restrict uncertified apps that perform direct CGM reading, sensor calibration, real-time glucose forecasting, predictive hypoglycemia alerts, or dose/range interpretation. `ddiary` needs a compliant `store` edition alongside a `full` edition for personal/sideloaded use. See [docs/architecture.md](../architecture.md) and [docs/spec.md](../spec.md) Section 9 for the full level breakdown.

## Decision
- Split functionality into three architectural levels enforced by Gradle modules:
  - **Level A (`store` + `full`):** ingestion, storage, display, manual diary, data hygiene (plausibility, air-shot detection), barcode/LLM meal logging, basal reminders, activity, widget/watch display.
  - **Level B (`full` only):** glycemic analytics (TIR/TBR/GMI, AGP), target range lines, app-computed delta/trend, threshold alerts (kept behind a build-time switch for future flexibility).
  - **Level F (`full` only):** direct CGM, calibration, unexplained-rise detection, personal timings, ISF, $K_{\text{carb}}$, forecasting, IOB/COB, What-if simulation, predictive alerts.
- Enforce the dependency rule: `A -> A`; `B -> A, B`; `F -> A, B, F`; `:app-store -> A` only; `:app-full -> A, B, F`.
- Add an automated Gradle fitness check once the modules exist to verify `:app-store` and all Level A modules have zero direct or transitive dependencies on Level B or Level F.
- Keep Level A clean enough to extract `store` into a separate repository if needed.

## Consequences
- **Positive:** `:app-store` binaries physically exclude Level B/F code, schemas, UI, and sensitive permissions, reducing store rejection risk and preventing accidental leakage.
- **Negative:** Two application entrypoints and stricter module boundaries require explicit extension points when `full` enriches Level A screens.

## Rejected Alternatives
- **Runtime feature flags (`FeatureCapabilities`) for the `store` edition:** Store review policies prohibit shipping hidden restricted capabilities in store binaries, and runtime flags do not stop Level B/F code or permissions from leaking into the store build. Runtime flags remain strictly for user settings inside `full`.
