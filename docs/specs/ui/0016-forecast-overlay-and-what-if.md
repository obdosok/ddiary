# UI Spec 0016: Forecast Overlay and What-if Control (`full`)

- **Status:** Approved (2026-12-20, [D337](../../journal.md); What-if placement settled by [D336](../../journal.md) and [D339](../../journal.md))
- **Epic:** [Later: Forecast, What-if & Predictive Alerts](../../epics.md#later-forecast-what-if--predictive-alerts)
- **Functional spec:** [spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [6.7](../../spec.md#67-live-analysis-and-hypoglycemia-risk-notifications-level-f-full-only), [6.8](../../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only); [AGENTS.md What-if limits](../../../AGENTS.md#hard-domain--safety-rules-t1d)
- **Module spec:** [docs/specs/0012-forecast.md](../0012-forecast.md), [ADR 0014](../../adr/0014-forecast-engine-contract-and-band.md); chart base: [UI spec 0006](0006-glucose-chart.md)
- **Edition / Level:** Level F (`full` only)
- **Prototype:** [UI prototype v16](prototype/README.md) (main `52ac38f7`): the What-if control on the chart icon row of the Home card is approved by the owner; the forecast overlay was approved from this text and built directly ([T10.66](../../tasks/C10/T10.66-forecast-overlay-prototype.md) closed as won't fix)

---

## 1. Purpose and Entry Points

- **Purpose:** show where the model expects glucose to go in the next 4 hours, with an honest uncertainty band, and let the user see how a hypothetical insulin amount would change that curve. It is a picture for self-analysis. It never says what to do: no dose, no timing, no "best" point, no target-reached marker ([spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
- **Entry points:** the chart card on Home and the fullscreen chart ([UI spec 0006](0006-glucose-chart.md)), in `full` only. On Home the overlay is always drawn when a forecast exists; the What-if control sits on the chart icon row of the Home card; the fullscreen chart has a Forecast chip among its span chips that hides and shows the overlay.

## 2. Fields and Validation

**Forecast overlay** (drawn right of "now" on the chart's own time axis, never over recorded readings)

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Forecast chip | Toggle chip among the span chips of the fullscreen chart only (the Home icon row has no room for it) | On when the model has ISF and carbohydrate factor, otherwise off and disabled with the reason | The choice is remembered; Home always shows the overlay when a forecast exists | `ForecastResult.health` |
| Forecast line | Dashed line from the current value | 4 h ahead | The engine's 4 h horizon ([D445](../../journal.md)); never drawn over the reading line; from 120 min the line turns lighter and dotted ("low confidence") | `ForecastResult.points`, `lowConfidenceFromMinutes` |
| Uncertainty band | Soft fan around the line, widening with time, no hard edge | — | Lower and upper edges from `lowMgDl` and `highMgDl`; the fan fades out, never a solid block; it is not a risk range | `ForecastPoint` |
| Caption | One short row under the chart, the whole row tappable, ending with a small info icon | "Forecast · a picture, not advice" | Always shown with the overlay; this line never moves behind the info popup; the model id and version, the legend and the insulin caveat are in the popup | `modelId`, `modelVersion` |
| Insulin caveat | Text inside the info popup, no visible marker | "The default curve is a generic 5 h action curve for rapid insulin. A personal curve will replace it after a backtest on your own history. The forecast is a picture of what the model expects, not advice." | Shown in the popup while the insulin curve origin is the default; hidden for a manual or personal curve (owner decision D344: fully behind the info icon) | parameter origin in `parameterVersion` |
| Range shading | The target band of [UI spec 0014](0014-level-b-basics.md) continues under the forecast | — | No special colouring of forecast points inside or outside the range | — |
| Readout | The existing touch-and-hold readout of 0006 | — | On forecast points reads "forecast 14:20 · 96 mg/dL (80–118)"; never lists doses | `DisplayUnit` |

- **Time axis** ([D343](../../journal.md)): while a forecast exists the chart's time axis is 4 h longer, as if the chart simply continued past now (UI spec 0006, "Forecast headroom"): the live window ends at now + 4 h and still starts 3 h before now, so the default window on Home is 7 h while a forecast exists and the pan range ends there too. There is no separate pane and no anchor rule: the line, the band and the simulated curve are ordinary drawings at their true times on the normal scale, clipped to the plot like everything else and starting at the first forecast point; a pan moves them with the readings, and they stay visible wherever they fall in the window. A thin vertical line at the first forecast point marks now; right of it the plot keeps its background.

**What-if control** (on the chart icon row of the Home card, [UI spec 0006](0006-glucose-chart.md); approved layout, prototype v16)

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Label and value | Two stacked lines at the left of the row, inset like the other content of the card: "What if" and the value, e.g. "0.0 U" | "0.0 U" | The value is always visible, also at zero; plain number with the unit; no verbs; the word "simulation" is drawn on the simulated curve, not here | - |
| Slider | 0 to 10 U, steps of 0.5 U (kept by the owner after trying it on his phone, D346), takes all the free width of the row (no cap), 48 dp high; a drawn slider, not the Material one, because Material keeps a fixed inset of about 10 dp per end that no thumb size removes: the track runs edge to edge (6 dp thick), the 18 dp round thumb stays inside it, and a tap or drag anywhere on the full width sets the step | **0** whenever the screen is entered | Starts at 0, never at a remembered or suggested value; moving it redraws only the simulated band in real time: the thumb follows the finger, the value moves in steps, and the curve is recalculated during the drag without waiting for the finger to stop (the newest value wins, the last curve stays until the next is ready, T10.83); no snapping, no tick or colour that marks a value as better, no haptic accent. **The 0.5 U step is open until the owner's phone check**: about 5 dp per step is coarse for an exact step, and a step of 1 U is the alternative | `WhatIfSimulation.simulate(context, units, insulinId)` |
| Simulated curve | Second line and band in a distinct style (solid thin line, hatched band) with the live forecast kept as a faint reference | Same as the live forecast at 0 | The hypothetical dose is at "now" only; a fixed label "simulation" is always drawn on it | `ForecastResult` |
| Icons | Now, jump to date, fullscreen, each 44 by 44 dp, to the right of the slider | - | UI spec 0006; no other control joins the row | - |

- **Value lifecycle:** there is no open or close control; 0 is "off". The value returns to 0 when the user leaves the Home tab, changes the edition, or the process restarts; nothing is stored, no event is created, nothing is written to the diary or `:core:data`.
- **Height:** the row replaces the former separate What-if row and gives the plot about 52 dp; the Home card's other contents (the activity band) may still move to the fullscreen chart, so nothing here assumes the card keeps them.
- **Hard limits (AGENTS.md):** no "best", "recommended" or "safe" dose or point is computed, drawn or named; the slider value is never copied to the diary and there is no "log this" or "use this" action; the control never starts pre-filled and no notification links to it.
- **Slow meals:** when a meal is in the window the curve may dip after the insulin outpaces the carbohydrate; it is drawn like any other part of the curve, without a label or a warning icon ([spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), observation of the owner).

## 3. States (Empty, Loading, Error, Success)

- **Success:** line, band and caption as above; refreshes when a new reading or a new record arrives.
- **Loading:** the overlay is absent until the first result; the chart stays interactive.
- **Insufficient data** (`INSUFFICIENT_DATA`: no ISF or carbohydrate factor, too few readings): no line; the chip is disabled; the caption reads "No forecast yet: insulin sensitivity and carbohydrate factor are not set" with a link to the model settings when they exist.
- **Stale** (`STALE`, the newest reading older than 20 minutes): no line; "No forecast: the latest reading is 25 min old".
- **Error:** a read failure is logged once with a trace id ([ADR 0008](../../adr/0008-error-logging-foundation.md)) and the overlay is absent with "Forecast unavailable"; the recorded chart is untouched.
- **What-if control** is disabled in the same cases (the slider is greyed out at 0, the value stays visible) and its reason is the same text as the caption.

## 4. Dialogs and Modals

- Info popup of the caption row (title "About this forecast"): the model id and version, the legend of the lighter dotted part (only when the forecast has one), and the default insulin curve text (only while the default curve is used) with its note that a personal curve will replace it and that the forecast is not a dose recommendation.
- None else; there is no confirmation because nothing is saved.

## 5. Navigation

- **Inbound:** the What-if control on the Home chart icon row and the Forecast chip of the fullscreen chart.
- **Outbound:** the info popup; the model settings (when they exist).
- **State preservation:** the Forecast chip is remembered; the What-if value is not (rotation keeps it while the Home tab stays open; leaving the tab or a process restart resets it to 0).

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `forecast_chip` | Forecast | Прогноз | Fullscreen span chip |
| `forecast_caption` | Forecast · a picture, not advice | Прогноз · картинка, не совет | The visible row; no arguments |
| `forecast_model` | Model %1$s v%2$d | Модель %1$s v%2$d | First line of the info popup; model id, version number (the "v" is part of the text) |
| `forecast_low_confidence` | Less certain | Менее уверенно | Legend for the lighter part |
| `forecast_info_button` | About this forecast | О прогнозе | Row action label of the caption row |
| `forecast_info_title` | About this forecast | О прогнозе | Info popup title |
| `forecast_info_body` | The default curve is a generic %1$d h action curve for rapid insulin. A personal curve will replace it after a backtest on your own history. The forecast is a picture of what the model expects, not advice. | Стандартная кривая — обобщённая кривая действия быстрого инсулина на %1$d ч. Личная кривая заменит её после проверки на вашей истории. Прогноз — картинка того, что ожидает модель, а не совет. | Default insulin curve text, hours as the argument |
| `forecast_info_close` | Close | Закрыть | Info popup button |
| `forecast_no_model_inputs` | No forecast yet: insulin sensitivity and carbohydrate factor are not set | Прогноза пока нет: не заданы чувствительность к инсулину и углеводный коэффициент | Insufficient data |
| `forecast_stale` | No forecast: the latest reading is %1$d min old | Прогноза нет: последнее измерение было %1$d мин назад | Stale |
| `forecast_unavailable` | Forecast unavailable | Прогноз недоступен | Error |
| `forecast_readout` | forecast %1$s · %2$s (%3$s–%4$s) | прогноз %1$s · %2$s (%3$s–%4$s) | time, value, band |
| `whatif_label` | What if | Что если | Stacked label of the icon row |
| `whatif_amount` | %1$s U | %1$s ЕД | The always-visible value of the icon row, including "0.0 U"; `whatif_value` is the simulated-curve label |
| `whatif_value` | +%1$s U (simulation) | +%1$s ЕД (симуляция) | Slider label |
| `whatif_simulation_label` | simulation | симуляция | Drawn on the curve |
| `whatif_note` | Simulation only. Nothing is saved. | Только симуляция. Ничего не сохраняется. | Info text of the label (tap) |

*(The `ru` copy and this file's docs-check allowlist entry were approved by the owner ([D337](../../journal.md)), as for [UI spec 0017](0017-glucose-alert-settings.md). The strings live in `:ui-full` resources, as built for [T10.65](../../tasks/C10/T10.65-glucose-alert-settings-screen.md).)*

## 7. Accessibility

- **Content descriptions:** the forecast line "Forecast, 4 hours, estimated range between 80 and 118 at 14:20" (a summary of the last point only); the slider "Simulation, 0 to 10 units"; the value label is a live region while the slider moves (throttled).
- **Touch targets:** the icons, the Forecast chip and the slider (48 dp high) are at least 44 dp; the caption row is a full-width tap target about 28 dp high (a deliberate exception to save height, owner D344); the slider also steps with the volume-style accessibility actions (increase and decrease by 0.5 U).
- **Dynamic text & layout:** at font scale 1.5 the caption wraps and the fullscreen chips scroll horizontally and the label of the icon row keeps its value visible (the slider narrows first); the control never covers the chart.
- **Contrast & semantics:** dashed, dotted and hatched styles carry the meaning, not colour alone; the simulation is always labelled with a word.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Forecast line, band, caption, caveat | F | `full` only | `:ui-full` (drawing, texts), `:app-full` (builds `ForecastContext`) | No dose, timing or advice wording ([spec 6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)) |
| What-if control | F | `full` only | `:ui-full` | Starts at 0, no best dose, never copied to the diary |
| Forecast and simulation values | F | `full` only | `:forecast` | [module spec 0012](../0012-forecast.md) |

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:ui-full` | `ForecastOverlay` (drawing on the chart canvas), `ForecastChip`, `WhatIfControl`, their state and actions ([T10.67](../../tasks/C10/T10.67-forecast-overlay-ui.md), [T10.68](../../tasks/C10/T10.68-what-if-strip.md)) |
| `:app-full` | A forecast provider: reads the diary and the `:model` snapshot, builds `ForecastContext`, runs the engine ([T09.13](../../tasks/C09/T09.13-forecast-provider-wiring.md)) |
