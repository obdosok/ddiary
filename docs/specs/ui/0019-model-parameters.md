# UI Spec 0019: Model Parameters

- **Status:** Draft
- **Epic:** [Later: Physiological Model](../../epics.md#later-physiological-model)
- **Functional spec:** [docs/spec.md 6.2–6.4](../../spec.md#62-automatic-personal-insulin-timing-estimation-level-f-full-only), [6.6](../../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)
- **Module spec:** [docs/specs/0011-model.md](../0011-model.md), [docs/specs/0009-data-f.md 3b](../0009-data-f.md), [UI spec 0005](0005-settings-and-basal-reminder.md)
- **Edition / Level:** Level F (`full` only); every element here is absent from `:app-store`
- **Mockup:** none yet; the screen is added to the prototype before its implementation task becomes `ready` ([README rule 1](README.md#rules))

---

## 1. Purpose and Entry Points

- **Purpose:** let the user enter the values the forecast and What-if use: body weight, a manual ISF, a manual carb factor, and a manual peak and duration per bolus insulin. Each value is shown with where it comes from. The screen only takes what the user enters: it never suggests a value, never says which value is right, and never talks about doses.
- **Entry points:** Settings → `full` section "Profile and model" → row "Model parameters" ([UI spec 0005](0005-settings-and-basal-reminder.md), [navigation map](navigation-map.md)). The row summary is "Weight set · ISF default · carb factor default", or "Body weight not set" when it is missing.

## 2. Fields and Validation

| Field | Input Type / Control | Default | Validation & Constraints | Domain Type / Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Body weight | Row with the value ("Not set" when empty); tap opens a number dialog in kg, one decimal | Not set | 20–300 kg; empty clears it | `ModelProfileRepository.setBodyWeight` |
| ISF | Row: value in the user's unit per U, and an origin line | Resolved value | Manual entry positive; empty clears the manual value | `ModelParameterSet.isf`, `setManualIsf` |
| Carb factor | Row: value in the user's unit per g, and an origin line | Resolved value | Manual entry positive; empty clears the manual value | `ModelParameterSet.carbFactor`, `setManualCarbFactor` |
| Insulin timing | One row per bolus insulin in the catalog (hidden ones only while they have a manual timing): name, "peak 55 min · duration 5 h", origin line | Default curve | Peak and duration in whole minutes, `0 < peak < duration / 2`; "Use default" clears the manual timing | `setManualTiming`, `clearManualTiming`, `DefaultInsulinCurves` |
| Caveat | Static text at the top of the screen | — | Always shown | — |

- **Origin lines:**
  - ISF: "Default: from your logged insulin, last 7 days"; "Manual"; or "No value: needs 3 days of logged insulin".
  - Carb factor: "Default: from body weight"; "Manual"; or "No value: enter body weight or a carb factor".
  - Timing: "Default for this insulin" or "Manual".
- **Derived values:** shown values come from `ModelSnapshotService.snapshotAt(now)`, the same resolution the forecast uses ([spec 0011](../0011-model.md)). ISF and the carb factor are stored in mg/dL and shown and entered in the user's unit: mg/dL whole, mmol/L with one decimal for ISF and two for the carb factor (`1 mmol/L = 18.0182 mg/dL`). The default peak and duration come from `DefaultInsulinCurves` for the insulin's catalog id.
- **Submission rules:** each dialog saves on "Save" and applies at once; there is no screen-level Save. Invalid input keeps the dialog open with the field message and writes nothing.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no body weight and no manual values: the rows show defaults or "No value"; while the carb factor has no value a notice under the caveat reads "Without a carb factor the forecast shows no effect of carbs."
- **Loading:** the rows show a placeholder line until the first snapshot arrives; a dialog's Save shows a progress dot while it writes.
- **Error:** a failed read shows "Could not load model parameters — try again" with Retry; a failed write keeps the dialog open with "Could not save — try again" and the entered value. Nothing is logged with values ([spec 0011](../0011-model.md)).
- **Success:** the row updates from the observed profile; a snackbar "Saved" confirms a change.

## 4. Dialogs and Modals

- **Body weight:** number field (kg), "Clear", "Cancel", "Save".
- **ISF / Carb factor:** number field in the user's unit, the current default shown below it as plain text ("Default now: 2.2 mmol/L per U", or "No default now"), "Use default" (clears the manual value), "Cancel", "Save".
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
| Insulin timing rows and dialog | F | `full` only | `:ui-full` | Entry only; the personal curve comes later and never replaces a value silently |
