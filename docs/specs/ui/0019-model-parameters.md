# UI Spec 0019: Model Parameters

- **Status:** Approved (2026-12-20)
- **Epic:** [Later: Physiological Model](../../epics.md#later-physiological-model)
- **Functional spec:** [docs/spec.md 6.2–6.4](../../spec.md#62-automatic-personal-insulin-timing-estimation-level-f-full-only), [6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)
- **Module spec:** [docs/specs/0011-model.md](../0011-model.md), [docs/specs/0009-data-f.md 3b](../0009-data-f.md), [UI spec 0005](0005-settings-and-basal-reminder.md)
- **Edition / Level:** Level F (`full` only); every element here is absent from `:app-store`
- **Mockup:** none; the owner approved the screen from this text without a prototype version ([D316](../../journal.md))

---

## 1. Purpose and Entry Points

- **Purpose:** let the user enter the values the forecast and What-if use: body weight, a manual ISF, a manual carb factor, the personal stomach emptying values (solid, liquid, solid start delay), and a manual peak and duration per bolus insulin. Each value is shown with where it comes from. The screen only takes what the user enters: it never suggests a value, never says which value is right, and never talks about doses.
- **Entry points:** Settings → `full` section "Profile and model" → row "Model parameters" ([UI spec 0005](0005-settings-and-basal-reminder.md), [navigation map](navigation-map.md)). The row summary is "Weight set · ISF default · carb factor default", or "Body weight not set" when it is missing.

## 2. Fields and Validation

| Field | Input Type / Control | Default | Validation & Constraints | Domain Type / Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Body weight | Row with the value ("Not set" when empty); tap opens a number dialog in kg, one decimal | Not set | 20–300 kg; empty clears it | `ModelProfileRepository.setBodyWeight` |
| ISF | Row: value in the user's unit per U, and an origin line | Resolved value | Manual entry positive; empty clears the manual value | `ModelParameterSet.isf`, `setManualIsf` |
| Carb factor | Row: value in the user's unit per g, and an origin line | Resolved value | Manual entry positive; empty clears the manual value | `ModelParameterSet.carbFactor`, `setManualCarbFactor` |
| Stomach emptying, solid | Row: "120 kcal/h" and an origin line | Resolved value (default 120) | Whole number 30–400 kcal/h; empty clears the manual value | `GastricEmptyingParameters.poolKcalPerHour`, `setManualSolidRate` |
| Stomach emptying, liquid | Row: "180 kcal/h" and an origin line | Resolved value (default 180) | Whole number 30–600 kcal/h; empty clears the manual value | `GastricEmptyingParameters.liquidKcalPerHour`, `setManualLiquidRate` |
| Solid start delay | Row: "30 min" and an origin line | Resolved value (default 30) | Whole number 0–120 min; empty clears the manual value | `GastricEmptyingParameters.lagMinutes`, `setManualSolidLag` |
| Insulin timing | One row per bolus insulin in the catalog (hidden ones only while they have a manual timing): name, "peak 55 min · duration 5 h", origin line | Default curve | Peak and duration in whole minutes, `0 < peak < duration / 2`; "Use default" clears the manual timing | `setManualTiming`, `clearManualTiming`, `DefaultInsulinCurves` |
| Caveat | Static text at the top of the screen | — | Always shown | — |

- **Origin lines:**
  - ISF: "Default: from your logged insulin, last 7 days"; "Manual"; or "No value: needs 3 days of logged insulin".
  - Carb factor: "Default: from body weight"; "Manual"; or "No value: enter body weight or a carb factor".
  - Stomach emptying and start delay: "Default: population estimate" or "Manual"; there is always a value, so no "No value" line.
  - Timing: "Default for this insulin" or "Manual".
- **Derived values:** shown values come from `ModelSnapshotService.snapshotAt(now)`, the same resolution the forecast uses ([spec 0011](../0011-model.md)). ISF and the carb factor are stored in mg/dL and shown and entered in the user's unit: mg/dL whole, mmol/L with one decimal for ISF and two for the carb factor (`1 mmol/L = 18.0182 mg/dL`). The default peak and duration come from `DefaultInsulinCurves` for the insulin's catalog id.
- **Emptying rows (T08.35):** the three rows follow the carb factor row and come before the insulin timing rows. They show only what is entered or the default; no proposal, no "outside the fitted range" notice, no word of advice. The food properties and the rescue thresholds never appear. The bounds are input sanity only (`hypothesis`). A manual value changes the Home COB and the forecast curve at once ([spec 0011](../0011-model.md) Behavior 14).
- **Submission rules:** each dialog saves on "Save" and applies at once; there is no screen-level Save. Invalid input keeps the dialog open with the field message and writes nothing.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no body weight and no manual values: the rows show defaults or "No value"; while the carb factor has no value a notice under the caveat reads "Without a carb factor the forecast shows no effect of carbs."
- **Loading:** the rows show a placeholder line until the first snapshot arrives; a dialog's Save shows a progress dot while it writes.
- **Error:** a failed read shows "Could not load model parameters — try again" with Retry; a failed write keeps the dialog open with "Could not save — try again" and the entered value. Nothing is logged with values ([spec 0011](../0011-model.md)).
- **Success:** the row updates from the observed profile; a snackbar "Saved" confirms a change.

## 4. Dialogs and Modals

- **Body weight:** number field (kg), "Clear", "Cancel", "Save".
- **ISF / Carb factor:** number field in the user's unit, the current default shown below it as plain text ("Default now: 2.2 mmol/L per U", or "No default now"), "Use default" (clears the manual value), "Cancel", "Save".
- **Stomach emptying and start delay:** one whole-number field with its unit (kcal/h or min), the default shown below it ("Default now: 120 kcal/h"), "Use default" (clears the manual value), "Cancel", "Save". An out-of-range or non-whole entry keeps the dialog open with the field message.
- **Insulin timing:** two number fields, peak and duration in minutes, the default shown below them, "Use default", "Cancel", "Save".
- No destructive confirmation: every change can be entered again.

## 5. Navigation

- **Inbound:** from Settings, no arguments.
- **Outbound:** back returns to Settings.
- **State preservation:** an open dialog keeps its entered text across a configuration change; process death drops an unsaved dialog.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `model_params_title` | Model parameters | Параметры модели | Screen and Settings row |
| `model_params_caveat` | These values are used only for the forecast and What-if. They are estimates, not treatment settings. A shorter insulin duration can miss a late low. | Эти значения используются только для прогноза и What-if. Это оценки, а не настройки лечения. Более короткое действие инсулина может не показать поздний низкий сахар. | |
| `model_params_no_carb_factor` | Without a carb factor the forecast shows no effect of carbs. | Без углеводного коэффициента прогноз не учитывает углеводы. | |
| `model_params_weight` | Body weight | Вес тела | |
| `model_params_weight_value` | %1$s kg | %1$s кг | one decimal |
| `model_params_not_set` | Not set | Не задан | |
| `model_params_isf` | ISF | ISF | |
| `model_params_carb_factor` | Carb factor | Углеводный коэффициент | |
| `model_params_isf_value` | %1$s %2$s per U | %1$s %2$s на ед. | value, unit |
| `model_params_carb_value` | %1$s %2$s per g | %1$s %2$s на г | value, unit |
| `model_params_origin_isf_default` | Default: from your logged insulin, last 7 days | По умолчанию: по записанному инсулину за 7 дней | |
| `model_params_origin_carb_default` | Default: from body weight | По умолчанию: по весу тела | |
| `model_params_origin_manual` | Manual | Вручную | |
| `model_params_origin_timing_default` | Default for this insulin | По умолчанию для этого инсулина | |
| `model_params_no_isf` | No value: needs 3 days of logged insulin | Нет значения: нужны 3 дня записей инсулина | |
| `model_params_no_carb` | No value: enter body weight or a carb factor | Нет значения: укажите вес или коэффициент | |
| `model_params_timing_value` | peak %1$d min · duration %2$s | пик %1$d мин · действие %2$s | `%2$s` hours and minutes |
| `model_params_peak` | Peak, min | Пик, мин | |
| `model_params_duration` | Duration, min | Длительность, мин | |
| `model_params_default_now` | Default now: %1$s | Сейчас по умолчанию: %1$s | |
| `model_params_no_default_now` | No default now | Значения по умолчанию сейчас нет | |
| `model_params_use_default` | Use default | По умолчанию | |
| `model_params_clear` | Clear | Очистить | |
| `model_params_weight_invalid` | Enter 20–300 kg | Введите от 20 до 300 кг | |
| `model_params_value_invalid` | Enter a number above 0 | Введите число больше 0 | |
| `model_params_timing_invalid` | The peak must be less than half the duration | Пик должен быть меньше половины длительности | |
| `model_params_load_failed` | Could not load model parameters — try again | Не удалось загрузить параметры — попробуйте ещё раз | |
| `model_params_save_failed` | Could not save — try again | Не удалось сохранить — попробуйте ещё раз | |
| `model_params_saved` | Saved | Сохранено | |
| `model_params_summary_no_weight` | Body weight not set | Вес не задан | Settings row summary |
| `model_params_emptying_solid` | Stomach emptying, solid | Опорожнение желудка, твёрдое | T08.35; row and dialog title |
| `model_params_emptying_liquid` | Stomach emptying, liquid | Опорожнение желудка, жидкое | T08.35 |
| `model_params_emptying_lag` | Solid start delay | Задержка твёрдого | T08.35 |
| `model_params_emptying_rate_value` | %1$d kcal/h | %1$d ккал/ч | T08.35; whole number |
| `model_params_emptying_lag_value` | %1$d min | %1$d мин | T08.35; whole number |
| `model_params_emptying_rate_unit` | kcal/h | ккал/ч | T08.35; field suffix |
| `model_params_emptying_lag_unit` | min | мин | T08.35; field suffix |
| `model_params_emptying_origin_default` | Default: population estimate | По умолчанию: средняя оценка | T08.35; the manual line reuses `model_params_origin_manual` |
| `model_params_emptying_solid_invalid` | Enter a whole number from 30 to 400 | Введите целое число от 30 до 400 | T08.35 |
| `model_params_emptying_liquid_invalid` | Enter a whole number from 30 to 600 | Введите целое число от 30 до 600 | T08.35 |
| `model_params_emptying_lag_invalid` | Enter a whole number from 0 to 120 | Введите целое число от 0 до 120 | T08.35 |

## 7. Accessibility

- Each row reads as one sentence: "ISF, 2.2 millimoles per litre per unit, default from your logged insulin".
- Origin is text, never colour alone; rows and dialog buttons have 48 dp targets; the caveat is a heading-level text read first.
- At `fontScale >= 1.5` the value and origin wrap under the label; the dialogs scroll.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Settings row "Model parameters" | F | `full` only | `:ui-full` | Rendered only in `full` |
| Caveat and no-carb-factor notice | F | `full` only | `:ui-full` | Always shown; no advice |
| Body weight, ISF, carb factor rows and dialogs | F | `full` only | `:ui-full` | Entry only; no suggested value |
| Stomach emptying and start delay rows and dialogs | F | `full` only | `:ui-full` | Entry only; no suggested value, no fit notice; food properties and rescue thresholds never shown |
| Insulin timing rows and dialog | F | `full` only | `:ui-full` | Entry only; the personal curve comes later and never replaces a value silently |
| Home IOB and COB lines, "IOB and COB" popup (section 9) | F | `full` only | `:ui-full` via the Home tile slots | A fact about the doses; no advice wording |

## 9. Home IOB and COB Lines (T10.62)

Owner-approved from the text ([D319](../../journal.md)). In `full` the Home Insulin and Food tiles (UI spec 0013 section 2) each gain one meta line, drawn by `:ui-full` through the tile slots; `store` shows neither line nor the popup.

| Element | Content | Rules | Source |
| :--- | :--- | :--- | :--- |
| IOB line (Insulin tile) | "IOB 2.1" | One decimal, below 0.05 U "IOB 0"; a failed snapshot "IOB —", never 0 | `ModelSnapshot.iobUnits` |
| COB line (Food tile) | "COB 24" | Whole grams; a failed snapshot "COB —", never 0 | `ModelSnapshot.cobGrams` (meal absorption version 3, [spec 0011 Behavior 14](../../specs/0011-model.md)) |
| "IOB and COB" popup | Title, the IOB text, the curve line, the COB text, Close | Opens on a tap on the Insulin tile in `full`; the Food tile tap still opens the meal | — |

- **COB text ships with the COB line:** the popup never explains a number Home does not show, so `home_model_popup_cob` and the "IOB and COB" title landed with the COB line ([T10.64](../../tasks/C10/T10.64-home-cob-line.md)).
- **Refresh:** `ModelSnapshotService.snapshotAt(now, offset)` on every insulin or meal change and once a minute; the tiles compute nothing.
- **Meaning:** IOB is the share of each bolus dose's glucose-lowering effect still to come on the insulin curve, not plasma insulin ([spec 10.12](../../spec.md), [D308](../../journal.md)); a fact about the doses, never a reason to act or to wait. The late-low caveat lives only in the popup, so Home never shows it twice next to the forecast's.
- **Banned words** in these lines, the popup and the spoken texts: wait, enough, cover, safe, stack, correction, "before injecting", "can inject", or any dose or timing suggestion; "not a dose recommendation" is the only sentence that names a dose.

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `home_tile_iob` | IOB %1$s | IOB %1$s | `%1$s` = units, one decimal, locale separator; "—" when the snapshot failed |
| `home_tile_cob` | COB %1$s | COB %1$s | `%1$s` = whole grams; "—" when the snapshot failed |
| `home_model_popup_title` | IOB and COB | IOB и COB | Popup title |
| `home_model_popup_iob` | The part of your bolus doses' glucose-lowering effect still to come on the insulin curve, in units. It is not insulin in the blood and not a dose recommendation. The default curve lasts 5 h; a shorter curve can miss a late low. A personal curve replaces it only after a backtest. | Часть сахароснижающего действия ваших болюсных доз, которая ещё впереди по кривой инсулина, в единицах. Это не инсулин в крови и не рекомендация дозы. Стандартная кривая длится 5 ч; более короткая кривая может пропустить поздний минимум. Личная кривая заменит её только после проверки на истории. | |
| `home_model_popup_curve_default` | Curve: default for your insulin | Кривая: стандартная для вашего инсулина | While any contributing dose uses a default curve |
| `home_model_popup_curve_manual` | Curve: your timing | Кривая: ваше время | When every contributing dose uses a manual timing |
| `home_model_popup_cob` | Carbs from the last 8 hours not yet absorbed, in grams. The stomach passes sugary and liquid food first and the rest at a steady pace, so a large or fatty meal takes longer. An estimate, not a recommendation. | Углеводы за последние 8 часов, которые ещё не усвоились, в граммах. Желудок сначала пропускает сладкое и жидкое, остальное — в ровном темпе, поэтому большая или жирная еда идёт дольше. Это оценка, не рекомендация. | Owner-approved 2026-12-21 |
| `home_iob_name` | IOB | IOB | Name in the spoken "no data" line |
| `home_cob_name` | COB | COB | Name in the spoken "no data" line |
| `home_model_popup_close` | Close | Закрыть | |
| `home_tile_iob_content_description` | IOB %1$s of effect still to come, %2$s | IOB, ещё впереди %1$s действия, %2$s | Appended to the spoken Insulin tile; `%1$s` = units plural, `%2$s` = "default curve" / "your timing" |
| `home_tile_iob_curve_default` | default curve | стандартная кривая | Spoken curve origin |
| `home_tile_iob_curve_manual` | your timing | ваше время | Spoken curve origin |
| `home_tile_cob_content_description` | COB %1$s grams not yet absorbed, estimate | COB, ещё не усвоено %1$s г, оценка | Appended to the spoken Food tile |
| `home_tile_model_no_value` | — | — | The value in `home_tile_iob` / `home_tile_cob` after a failed snapshot; its own key, so no other tile's string changes it |
| `home_tile_model_no_data` | %1$s, no data | %1$s, нет данных | Spoken line after a failed snapshot; `%1$s` = "IOB" or "COB" |
