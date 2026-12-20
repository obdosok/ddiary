# Module Spec: `:model` — Physiological Parameters

Level F KMP module, `full` only (`com.ddiary.model`). See [spec 6.1–6.5](../spec.md#61-model-goal-and-concept-level-f-full-only), [spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only), [docs/architecture.md 2.2](../architecture.md#22-module-catalog-kmp-vs-android), and [spec 0009](0009-data-f.md).

## Why

- The forecast, the What-if band and the retrospective views need the user's insulin action, ISF and carbohydrate effect; these are estimated from the diary history, and each estimate must stay comparable and replaceable as methods change ([spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)).

## Public Types & Entrypoints

- `ModelVersion(modelId, version)` (T08.20): the tag of a parameter set; `modelId` is not blank, `version` is at least 1.

## Behavior & Invariants

1. **Isolation:** Level A data is read only through `:diary` ports; model state is stored only in `:data-f`.
2. **Versioned parameters:** every parameter set carries its `ModelVersion`; a change of a method or a constant is a new version.
3. **No advice:** the module computes descriptive parameters only; it never proposes a dose, a dose time or a "best" value.

## Constraints

- Deterministic: the same history and settings give the same parameters; time comes from `Clock`.
- No logging of glucose, doses, meals or parameter values.

## Out of Scope

- The forecast engine and What-if simulation (`:forecast`), alerts, and UI.
