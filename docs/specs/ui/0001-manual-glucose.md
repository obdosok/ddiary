# UI Spec 0001: Manual Glucose Entry (Composer Glucose Form)

- **Status:** Approved (2026-12-14, EP02a revision; the EP01 version was approved 2026-12-13; [T10.25](../../tasks/C10/T10.25-revise-ui-spec-0001-into-composer-glucose-form.md))
- **Epic:** [EP02a](../../epics.md#ep02a--app-shell--diary) (first built in [EP01](../../epics.md#ep01--walking-skeleton))
- **Functional spec:** [docs/spec.md 2.1–2.2](../../spec.md#21-glucose-data-sources-mixed-levels-a-f), [5.1](../../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [8.3](../../spec.md#83-multilingual-localization-level-a)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md)
- **Edition / Level:** Level A (`store` + `full`)
- **Prototype:** [UI prototype v7](prototype/README.md) — the Glucose tab of the ＋ sheet; the sheet frame, time chip, Save undo, and discard dialog are in [UI spec 0013](0013-home-and-app-shell.md)

**What changed from EP01:** the EP01 start screen becomes the Glucose form of the composer (navigation map rule 2). The value field, validation, out-of-range dialog, trace and logging rules stay. The form has no list of its own (readings show on Home and in History), the Date and Time buttons give way to the shared `TimeChip`, Save is the 56 dp sheet action followed by the "Saved" snackbar, and the editor from History reuses this form.

---

## 1. Purpose and Entry Points

- **Purpose:** record a fingerstick glucose reading. The value travels from the form through the diary entry service to local storage; Home and History show it. The form never interprets a value or gives advice; `ddiary` is not a medical device.
- **Entry points:** the Glucose tab of the ＋ composer sheet (the sheet opens on Insulin in EP02a, [D125](../../journal.md)); a manual glucose record in History or on Home opens the same form as the editor (T04.14). A new form starts with an empty value and time Now.
- **Not on this form:** a list of readings (Home and History), CGM or sensor data, the chart, and a unit switch (the display unit comes from Settings, T04.12).

## 2. Fields and Validation

The default display unit is **mg/dL**. The input is always in the current display unit and is converted through `:core:domain`; the form has no unit switch. The unit comes from the display-unit setting (default mg/dL; changed in Settings from T04.12) and applies live.

| Field | Input type / control | Default | Validation and constraints | Domain type / mapping |
| :--- | :--- | :--- | :--- | :--- |
| Glucose value | Single-line text field with a numeric keyboard; hint "e.g. 124" in mg/dL or "e.g. 6.9" in mmol/L | Empty | Required. Must be a positive, finite number in the current unit; empty, text that is not a number, and zero or negative values are rejected inline. A decimal point or a decimal comma is accepted. The value is not rounded on input. | A glucose value from the core domain, constructed from the current unit by the shared unit layer. The UI never multiplies or divides by 18.0182 itself. |
| Time | `TimeChip` from [UI spec 0013](0013-home-and-app-shell.md): "Now ▾", `−60` `−30` `−10`, date and time pickers; `−30` `−10` `+10` `+30` in the editor | Now, captured when the form opens | Never in the future (clamped to now). The local date and time are stored as the exact UTC instant plus the UTC offset in effect at that local date and time; editing across a daylight-saving change stores the offset that applied then. | `EventTime` through the injected time-zone converter; the state holder never reads the phone's time zone directly. |
| Save | 56 dp primary action in the sheet footer | Enabled whenever a save is not in progress | Validation runs when Save is tapped. Save stays enabled with an empty field so the "enter a value" message can be shown; it is disabled while a save is in progress. | Calls the diary glucose entry service with a manual source and an explicit out-of-range confirmation flag. |

*Time-zone conversion:* an edited local date and time become an exact UTC instant plus the offset in effect at that local time, so a backdated reading across a daylight-saving change keeps the correct local time. The screen asks a time-zone converter built in T10.1 (it uses the phone's current zone rules) and never reads the phone's time zone directly. The "now" default uses the current instant and offset. A test checks a local time just before and just after a DST change and expects different offsets (for example Europe/Warsaw 2026-03-29 01:59 -> +01:00 and 03:00 -> +02:00).

**Derived values**

- A saved value, and the readings on Home and in History, are displayed through the shared display-unit formatter from the module spec. mg/dL is shown as a whole number; mmol/L is shown with one decimal.
- The out-of-range decision is **not** made in this screen. The state holder asks the diary entry service to save; the service classifies the reading. If the reading is outside the usual range and has not been confirmed, the service refuses the write and the screen shows a confirmation dialog.
- The dialog shows the usual range in the current unit. The bounds come from the plausible-range definition in `:core:domain` and are formatted by the same formatter as a reading, never typed as a second constant. In EP01's mg/dL this reads "30–500 mg/dL"; when the EP02 unit setting can select mmol/L, the same bounds format as "1.7–27.7 mmol/L" (not hand-written "1.7–27.8").

**Submission rules**

- One Save tap is one user action. It creates exactly one trace reference for logging and reuses it for the confirmation retry of that same save. The next Save tap creates a new one.
- An out-of-range reading is written only after the user confirms the neutral dialog. Dismissing the dialog writes nothing and keeps the entered value and time.
- There is no draft record: only a completed save writes a reading. Editing an existing reading goes through the edit use-case (T04.14), keeps its id and source, and is not re-checked for out-of-range unless the value changes; delete is in UI spec 0004.
- While a save is running, the value, date, and time controls are disabled and the Save button shows "Saving…" so a double tap cannot create two readings.

## 3. States (Empty, Loading, Error, Success)

**Empty**

- A new form has an empty value field with the unit hint and the time Now; the line "Values outside 30–500 mg/dL are saved after a neutral confirmation." sits under the field (the range formatted in the current unit).

**Loading**

- The form reads nothing before Save. A save in progress shows "Saving…" in Save and disables the field, the time chip, and Save so a double tap cannot create two readings; there is no full-screen spinner.

**Error**

- Empty value: inline message "Enter a glucose value." under the field; the field is marked as an error and the message is announced.
- Text that is not a number: inline message "Enter a number."
- A number that is zero or negative: inline message "Enter a value greater than 0."
- Storage failure: the banner "Couldn't save. The value is still in the field." above the footer. The value and time are kept, Save is enabled again, and a second Save is a new action with a new trace reference. No technical detail, no value, and no advice is shown.
- A storage failure is logged by the diary entry service as `diary.glucose_write_failed` with the trace reference; the form does not log it again. Only an unexpected save failure the service did not log is logged by the form as `ui.manual_glucose_save_failed`. Records contain the redacted error and never the glucose value, the event time, or other health data.
- Inline errors use text plus the error colour and border; they never rely on colour alone. An out-of-range value is **not** an error state and is never shown in red or with alarm wording.

**Success**

- The sheet closes and the "Saved" snackbar from UI spec 0013 is shown (its Undo arrives with T04.19); the reading appears on Home and in History when the storage observation emits.
- A saved out-of-range reading appears like any other reading and carries the neutral "Outside usual range" marker wherever readings are listed.
- Saving the same value twice creates two readings; manual glucose entries are not deduplicated.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions and dismissal |
| :--- | :--- | :--- | :--- |
| Out-of-range confirmation | After Save, when the diary service reports that the value is outside the usual range and has not been confirmed | Title "Outside usual range"; message "Value is outside the usual range 30–500 mg/dL. Save anyway?" with the formatted range in the current display unit (for example "30–500 mg/dL"; the mmol/L equivalent is "1.7–27.7 mmol/L") | "Save anyway" saves the reading with the same trace reference. "Cancel", the back gesture, or a tap outside the dialog dismisses it, writes nothing, and keeps the entered value and time. Wording and styling are neutral: no red, no alarm icon, no "dangerous", no "error", and no advice. |
The discard-changes dialog and the date and time pickers belong to the sheet ([UI spec 0013](0013-home-and-app-shell.md)); delete is in UI spec 0004. The out-of-range dialog is the only dialog of this form.

## 5. Navigation

- **Inbound:** the Glucose tab of a new sheet; the editor with a record id.
- **Outbound:** Save closes the sheet; Cancel, back, or swipe closes it after the discard dialog when needed. With the out-of-range dialog open, back dismisses the dialog as Cancel.
- **State preservation:** the form state holder survives a configuration change, so the entered value, selected time, inline error, and open dialog are kept across rotation. On process death unsaved input is not restored and no partial reading exists; a completed save is already durable.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:ui-core` | `GlucoseForm` (layout), `GlucoseFormViewModel` + `GlucoseFormUiState`, `GlucoseOutOfRangeDialog`, the existing parsing, formatting, and failure-logging helpers of the EP01 screen (kept, renamed where they name the old screen) |
| tests | state-holder tests split into validation, out-of-range flow, and save failure |

## 6. String Keys for Localization

All user-facing copy, including error messages, dialog buttons, progress labels, and the accessibility description of the out-of-range marker, is defined below. English lives in `res/values/strings.xml`; Russian lives in `res/values-ru/strings.xml`. The visible unit symbol is a resource, so `ru` can use local unit notation.

| String key | English (`en`) | Russian (`ru`) | Notes / placeholders |
| :--- | :--- | :--- | :--- |
| `manual_glucose_title` | Glucose | Глюкоза | Screen title |
| `manual_glucose_value_label` | Glucose value | Значение глюкозы | Text-field label |
| `manual_glucose_value_hint_mg_dl` | e.g. 124 | например 124 | Hint in mg/dL |
| `manual_glucose_value_hint_mmol_l` | e.g. 6.9 | например 6,9 | Hint in mmol/L; decimal comma in `ru` |
| `manual_glucose_unit_mg_dl` | mg/dL | мг/дл | Visible unit label |
| `manual_glucose_unit_mmol_l` | mmol/L | ммоль/л | Visible unit label |
| `common_save` | Save | Сохранить | Primary action |
| `common_cancel` | Cancel | Отмена | Dialog dismissal |
| `common_ok` | OK | ОК | Picker confirmation |
| `manual_glucose_error_required` | Enter a glucose value. | Введите значение глюкозы. | Empty field |
| `manual_glucose_error_not_a_number` | Enter a number. | Введите число. | Parse failure |
| `manual_glucose_error_not_positive` | Enter a value greater than 0. | Введите значение больше 0. | Zero or negative |
| `manual_glucose_out_of_range_title` | Outside usual range | Вне обычного диапазона | Dialog title; neutral wording |
| `manual_glucose_out_of_range_message` | Value is outside the usual range %1$s. Save anyway? | Значение вне обычного диапазона %1$s. Всё равно сохранить? | `%1$s` is the whole formatted range, e.g. "30–500 mg/dL" or "1.7–27.7 mmol/L" |
| `manual_glucose_out_of_range_confirm` | Save anyway | Всё равно сохранить | Confirmation button; not a recommendation |
| `manual_glucose_out_of_range_marker` | Outside usual range | Вне обычного диапазона | Neutral row marker; text, not color |
| `manual_glucose_out_of_range_marker_content_description` | This reading is outside the usual range. | Это измерение вне обычного диапазона. | Spoken description of the marker; no interpretation |
| `manual_glucose_save_error` | Couldn't save. The value is still in the field. | Не удалось сохранить. Значение осталось в поле. | Generic; input preserved |
| `manual_glucose_saving` | Saving… | Сохранение… | Save-button progress |
| `manual_glucose_range_hint` | Values outside %1$s are saved after a neutral confirmation. | Значения вне %1$s сохраняются после нейтрального подтверждения. | `%1$s` is the formatted range |
| `composer_tab_glucose` | Glucose | Глюкоза | Tab label, owned by UI spec 0013 |

**Removed in this revision** (no longer used once the EP01 screen is retired in T11.28): `manual_glucose_date_label`, `manual_glucose_time_label`, `manual_glucose_empty_title`, `manual_glucose_empty_body`, `manual_glucose_list_heading`, `manual_glucose_loading`, `manual_glucose_list_error`, `manual_glucose_saved` (replaced by `composer_saved`), `manual_glucose_date_picker_title`, `manual_glucose_time_picker_title`, and the `ui.manual_glucose_list_failed` event code; `common_retry` stays for other screens.

No sentence is assembled by concatenating resources: the out-of-range sentence is one resource with placeholders, and the range is formatted as a value before it is passed in.

## 7. Accessibility

- **Content descriptions:** every control has a visible text label. The out-of-range marker, wherever readings are listed, is text and also carries the spoken description "This reading is outside the usual range."
- **Touch targets:** time chips and dialog actions are at least 48 dp; Save is 56 dp high.
- **Dynamic text and layout:** at font scale 1.5 and 2.0 the field, labels, and dialog text wrap and grow instead of clipping; the form scrolls inside the sheet and Save stays visible above the keyboard (`imePadding()`).
- **Contrast and semantics:** text and essential borders meet WCAG AA in the design-system light and dark schemes. Focus order is the tab row, time chip, value field, then Save.
- **Errors and announcements:** inline validation messages are announced (polite live region), linked to the field, and do not steal focus. "Saving…" and the "Saved" snackbar are announced without moving focus.
- **Color independence:** validation errors use text plus a border; the out-of-range marker is a neutral text label; no state is communicated only by colour.
- **Dialog behavior:** the out-of-range dialog traps focus, has a clear title, starts with focus on its content, and returns focus to Save when dismissed. Back dismisses it as Cancel.
- **Keyboard:** the value field opens a numeric keyboard with a decimal separator; its keyboard action is Done. No action requires a long press.

## 8. Edition and Level of Every Element

| UI element / slot | Level | Edition | Owner module | Notes / safety constraint |
| :--- | :---: | :---: | :--- | :--- |
| Glucose form: value field, time chip, range hint | A | `store + full` | `:ui-core` | No interpretation of the value. |
| Out-of-range confirmation dialog and neutral marker | A | `store + full` | `:ui-core` | Neutral wording and styling; no red, no alarm, no clinical advice; writes only after confirmation. |
| Save action, trace reference, logger event codes | A | `store + full` | `:ui-core` / `:core:common` / `:diary` | One trace reference per save; the diary service logs `diary.glucose_write_failed`; never health data. |
| `en` and `ru` string resources | A | `store + full` | `:ui-core` | All copy in both locales. |
| Display-unit formatting and locale resolution | A | `store + full` | `:ui-core` / `:core:domain` | mg/dL default; the unit follows the live setting. |
| Date/time storage as an exact UTC instant plus UTC offset | A | `store + full` | `:core:domain` / `:ui-core` | Converted by the injected time-zone converter. |
| Level B target lines, delta, alerts | B | `full` only | `:app-full` | Not present on this screen and not linked into `:ui-core`. |
| Level F forecast, calibration, unexplained rises | F | `full` only | `:app-full` / Level F modules | Not present on this screen; pure Level A extension slots exist elsewhere for the chart. |

The form is entirely Level A. It has no Level B/F element, no runtime feature flag, and no edition check. A missing Level B/F feature is a build-time absence in `:app-store`, not something this form hides. The `full`-only "use for sensor calibration" flag (spec 3.3, Level F) is added later by a `full` module, not here.
