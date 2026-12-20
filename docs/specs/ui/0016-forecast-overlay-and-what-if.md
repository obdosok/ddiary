# UI Spec 0016: Forecast Overlay and What-if Strip (`full`)

- **Status:** Approved (2026-12-20, [D337](../../journal.md))
- **Epic:** [Later: Forecast, What-if & Predictive Alerts](../../epics.md#later-forecast-what-if--predictive-alerts)
- **Functional spec:** [spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [6.7](../../spec.md#67-live-analysis-and-hypoglycemia-risk-notifications-level-f-full-only), [6.8](../../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only); [AGENTS.md What-if limits](../../../AGENTS.md#hard-domain--safety-rules-t1d)
- **Module spec:** [docs/specs/0012-forecast.md](../0012-forecast.md), [ADR 0014](../../adr/0014-forecast-engine-contract-and-band.md); chart base: [UI spec 0006](0006-glucose-chart.md)
- **Edition / Level:** Level F (`full` only)
- **Prototype:** pending; the version is assigned in merge order when the prototype PR to main is opened ([D321](../../journal.md), [T10.66](../../tasks/C10/T10.66-forecast-overlay-prototype.md))

---

## 1. Purpose and Entry Points

- **Purpose:** show where the model expects glucose to go in the next 3 hours, with an honest uncertainty band, and let the user see how a hypothetical insulin amount would change that curve. It is a picture for self-analysis. It never says what to do: no dose, no timing, no "best" point, no target-reached marker ([spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
- **Entry points:** the chart card on Home and the fullscreen chart ([UI spec 0006](0006-glucose-chart.md)), in `full` only. The Forecast chip of the chart toolbar turns the overlay on and off; the What-if strip opens from the same toolbar.

## 2. Fields and Validation

**Forecast overlay** (drawn to the right of "now" on the chart, never over recorded readings)

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Forecast chip | Toggle chip in the toolbar | On when the model has ISF and carbohydrate factor, otherwise off and disabled with the reason | The choice is remembered | `ForecastResult.health` |
| Forecast line | Dashed line from the current value | 3 h ahead | Up to 4 h only if the span allows; never drawn over the reading line; from 120 min the line turns lighter and dotted ("low confidence") | `ForecastResult.points`, `lowConfidenceFromMinutes` |
| Uncertainty band | Soft fan around the line, widening with time, no hard edge | — | Lower and upper edges from `lowMgDl` and `highMgDl`; the fan fades out, never a solid block; it is not a risk range | `ForecastPoint` |
| Caption | Small text under the chart | "Forecast · model baseline v1 · a picture, not advice" | Always shown with the overlay; the model id and version come from the result | `modelId`, `modelVersion` |
| Insulin caveat | Info line with an info button | "Using the default insulin curve (5 h). A shorter curve can miss a late low." | Shown while the insulin curve origin is the default; hidden for a manual or personal curve | parameter origin in `parameterVersions` |
| Range shading | The target band of [UI spec 0014](0014-level-b-basics.md) continues under the forecast | — | No special colouring of forecast points inside or outside the range | — |
| Readout | The existing touch-and-hold readout of 0006 | — | On forecast points reads "forecast 14:20 · 96 mg/dL (80–118)"; never lists doses | `DisplayUnit` |

**What-if strip** (a strip under the chart, opened by the What-if chip)

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Slider | 0 to 10 U, steps of 0.5 U | **0** every time the strip opens | Starts at 0, never at a remembered or suggested value; moving it redraws only the simulated band in real time; no snapping, no tick or colour that marks a value as better, no haptic accent | `WhatIfSimulation.simulate(context, units)` |
| Simulated curve | Second line and band in a distinct style (solid thin line, hatched band) with the live forecast kept as a faint reference | Same as the live forecast at 0 | The hypothetical dose is at "now" only; a fixed label "simulation" is always drawn on it | `ForecastResult` |
| Value label | "+2.5 U (simulation)" | "+0 U" | Plain number and the word simulation; no verbs ("take", "inject", "dose of") | — |
| Close | Button | — | Closing or leaving the screen discards the value; nothing is stored, no event is created, nothing is written to the diary or `:core:data` | — |

- **Hard limits (AGENTS.md):** no "best", "recommended" or "safe" dose or point is computed, drawn or named; the slider value is never copied to the diary and there is no "log this" or "use this" action; the strip never opens pre-filled and never from a notification.
- **Slow meals:** when a meal is in the window the curve may dip after the insulin outpaces the carbohydrate; it is drawn like any other part of the curve, without a label or a warning icon ([spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), observation of the owner).

## 3. States (Empty, Loading, Error, Success)

- **Success:** line, band and caption as above; refreshes when a new reading or a new record arrives.
- **Loading:** the overlay is absent until the first result; the chart stays interactive.
- **Insufficient data** (`INSUFFICIENT_DATA`: no ISF or carbohydrate factor, too few readings): no line; the chip is disabled; the caption reads "No forecast yet: insulin sensitivity and carbohydrate factor are not set" with a link to the model settings when they exist.
- **Stale** (`STALE`, the newest reading older than 20 minutes): no line; "No forecast: the latest reading is 25 min old".
- **Error:** a read failure is logged once with a trace id ([ADR 0008](../../adr/0008-error-logging-foundation.md)) and the overlay is absent with "Forecast unavailable"; the recorded chart is untouched.
- **What-if strip** is disabled in the same cases, with the same reason text.

## 4. Dialogs and Modals

- Info popup of the insulin caveat: what the default curve is, that a personal curve will replace it after a backtest, and that the forecast is not a dose recommendation.
- None else; there is no confirmation because nothing is saved.

## 5. Navigation

- **Inbound:** the toolbar chips on the Home chart card and the fullscreen chart.
- **Outbound:** the info popup; the model settings (when they exist).
- **State preservation:** the Forecast chip is remembered; the What-if value and open state are not (rotation keeps the value only while the strip stays open; process death resets it to 0 and closed).

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `forecast_chip` | Forecast | Прогноз | Toolbar chip |
| `forecast_caption` | Forecast · model %1$s %2$s · a picture, not advice | Прогноз · модель %1$s %2$s · картинка, не совет | model id, version |
| `forecast_low_confidence` | Less certain | Менее уверенно | Legend for the lighter part |
| `forecast_insulin_default` | Using the default insulin curve (%1$d h). A shorter curve can miss a late low. | Используется стандартная кривая инсулина (%1$d ч). Более короткая кривая может пропустить поздний минимум. | Info line |
| `forecast_no_model_inputs` | No forecast yet: insulin sensitivity and carbohydrate factor are not set | Прогноза пока нет: не заданы чувствительность к инсулину и углеводный коэффициент | Insufficient data |
| `forecast_stale` | No forecast: the latest reading is %1$d min old | Прогноза нет: последнее измерение было %1$d мин назад | Stale |
| `forecast_unavailable` | Forecast unavailable | Прогноз недоступен | Error |
| `forecast_readout` | forecast %1$s · %2$s (%3$s–%4$s) | прогноз %1$s · %2$s (%3$s–%4$s) | time, value, band |
| `whatif_chip` | What-if | Что если | Toolbar chip |
| `whatif_value` | +%1$s U (simulation) | +%1$s ЕД (симуляция) | Slider label |
| `whatif_simulation_label` | simulation | симуляция | Drawn on the curve |
| `whatif_note` | Simulation only. Nothing is saved. | Только симуляция. Ничего не сохраняется. | Under the slider |
| `whatif_close` | Close | Закрыть | — |

*(The `ru` copy and this file's docs-check allowlist entry were approved by the owner ([D337](../../journal.md)), as for [UI spec 0017](0017-glucose-alert-settings.md). The strings live in `:ui-full` resources, as built for [T10.65](../../tasks/C10/T10.65-glucose-alert-settings-screen.md).)*

## 7. Accessibility

- **Content descriptions:** the forecast line "Forecast, 3 hours, estimated range between 80 and 118 at 14:20" (a summary of the last point only); the slider "Simulation, 0 to 10 units"; the value label is a live region while the slider moves (throttled).
- **Touch targets:** chips and the slider thumb at least 48 dp; the slider also steps with the volume-style accessibility actions (increase and decrease by 0.5 U).
- **Dynamic text & layout:** at font scale 1.5 the caption wraps and the chips scroll horizontally; the strip never covers the chart's last readings.
- **Contrast & semantics:** dashed, dotted and hatched styles carry the meaning, not colour alone; the simulation is always labelled with a word.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Forecast line, band, caption, caveat | F | `full` only | `:ui-full` (drawing, texts), `:app-full` (builds `ForecastContext`) | No dose, timing or advice wording ([spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)) |
| What-if strip | F | `full` only | `:ui-full` | Starts at 0, no best dose, never copied to the diary |
| Forecast and simulation values | F | `full` only | `:forecast` | [module spec 0012](../0012-forecast.md) |

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:ui-full` | `ForecastOverlay` (drawing on the chart canvas), `ForecastChips`, `WhatIfStrip`, their state and actions ([T10.67](../../tasks/C10/T10.67-forecast-overlay-ui.md), [T10.68](../../tasks/C10/T10.68-what-if-strip.md)) |
| `:app-full` | A forecast provider: reads the diary and the `:model` snapshot, builds `ForecastContext`, runs the engine ([T09.13](../../tasks/C09/T09.13-forecast-provider-wiring.md)) |
