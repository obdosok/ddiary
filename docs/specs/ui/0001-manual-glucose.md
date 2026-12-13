# UI Spec 0001: Manual Glucose Entry & List

- **Status:** Approved (2026-12-13)
- **Epic:** [EP01](../../epics.md#ep01--walking-skeleton)
- **Functional spec:** [docs/spec.md 2.1–2.2](../../spec.md#21-glucose-data-sources-mixed-levels-a-f), [5.1](../../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [8.3](../../spec.md#83-multilingual-localization-level-a)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md)
- **Edition / Level:** Level A (`store` + `full`)

---

## 1. Purpose and Entry Points

- **Purpose:** let the user record a fingerstick glucose reading and see the saved readings, newest first. This is the only screen in EP01 and the visible end of the manual-glucose vertical slice: the value travels from this screen through the diary entry service to local storage and back into the list.
- **Entry points:** the app launcher opens this screen directly. There is one activity, no navigation graph, no deep link, and no argument. The screen starts with an empty value field, date and time set to "now", and the reading list loading.
- **Not on this screen:** editing or deleting a reading (EP02), changing the display unit or language (EP02 settings), CGM or sensor data, insulin, meals, and the chart. The screen never interprets a value or gives advice; `ddiary` is not a medical device.

## 2. Fields and Validation

The default display unit is **mg/dL**. The input is always in the current display unit and is converted through `:core:domain`; the screen has no unit switch. The unit comes from a setting whose default is mg/dL, and the settings UI arrives in EP02. In EP01 the screen therefore always runs with mg/dL.

| Field | Input type / control | Default | Validation and constraints | Domain type / mapping |
| :--- | :--- | :--- | :--- | :--- |
| Glucose value | Single-line text field with a numeric keyboard; hint "e.g. 124" in mg/dL or "e.g. 6.9" in mmol/L | Empty | Required. Must be a positive, finite number in the current unit; empty, text that is not a number, and zero or negative values are rejected inline. A decimal point or a decimal comma is accepted. The value is not rounded on input. | A glucose value from the core domain, constructed from the current unit by the shared unit layer. The UI never multiplies or divides by 18.0182 itself. |
| Date | Date picker opened from a labelled "Date" button | Today, in the device's current local date, captured when the screen opens | Required. The picker always yields a valid date; there is no free-text date entry. | Part of `EventTime`. |
| Time | Time picker opened from a labelled "Time" button | Now, captured when the screen opens | Required. The picker always yields a valid time; there is no free-text time entry. | Part of `EventTime`. |
| Date and time together | Derived from the two pickers; not a separate visible field | Now | The local date and time are stored as the exact UTC instant plus the UTC offset in effect at that local date and time. Editing a date or time across a daylight-saving change stores the offset that applied then. | `EventTime` through the injected time-zone converter; the state holder never reads the phone's time zone directly. |
| Save | Primary button, full width below the fields | Enabled whenever a save is not in progress | Validation runs when Save is tapped. Save stays enabled with an empty field so the "enter a value" message can be shown; it is disabled while a save is in progress. | Calls the diary glucose entry service with a manual source and an explicit out-of-range confirmation flag. |

*Time-zone conversion:* an edited local date and time become an exact UTC instant plus the offset in effect at that local time, so a backdated reading across a daylight-saving change keeps the correct local time. The screen asks a time-zone converter built in T10.1 (it uses the phone's current zone rules) and never reads the phone's time zone directly. The "now" default uses the current instant and offset. A test checks a local time just before and just after a DST change and expects different offsets (for example Europe/Warsaw 2026-03-29 01:59 -> +01:00 and 03:00 -> +02:00).

**Derived values**

- A saved value and the values in the list are displayed through the shared display-unit formatter from the module spec. mg/dL is shown as a whole number; mmol/L is shown with one decimal.
- The out-of-range decision is **not** made in this screen. The state holder asks the diary entry service to save; the service classifies the reading. If the reading is outside the usual range and has not been confirmed, the service refuses the write and the screen shows a confirmation dialog.
- The dialog shows the usual range in the current unit. The bounds come from the plausible-range definition in `:core:domain` and are formatted by the same formatter as a reading, never typed as a second constant. In EP01's mg/dL this reads "30–500 mg/dL"; when the EP02 unit setting can select mmol/L, the same bounds format as "1.7–27.7 mmol/L" (not hand-written "1.7–27.8").
- The list order is newest first. Storage returns readings in ascending event-time order (id as tie-break); the screen sorts the displayed list by event time descending, then id descending. The screen never reorders the repository or stores a new order.

**Submission rules**

- One Save tap is one user action. It creates exactly one trace reference for logging and reuses it for the confirmation retry of that same save. The next Save tap creates a new one.
- An out-of-range reading is written only after the user confirms the neutral dialog. Dismissing the dialog writes nothing and keeps the entered value and time.
- There is no edit and no delete in EP01. There is no draft record: only a completed save writes a reading.
- While a save is running, the value, date, and time controls are disabled and the Save button shows "Saving…" so a double tap cannot create two readings.

## 3. States (Empty, Loading, Error, Success)

**Empty**

- After a successful list load with no readings, the list area shows the title "No readings yet" and the sentence "Enter your first glucose value above." The input remains available.
- The empty state appears only after loading finishes; it is not shown while the first load is still running.

**Loading**

- The first list load shows a progress indicator with "Loading readings…". The value, date, and time fields remain usable while the list loads.
- A save in progress shows "Saving…" in the Save button and disables the fields and the button. The list stays visible and reactive.
- There is no full-screen blocking spinner for a save; the rest of the screen stays readable.

**Error**

- Empty value: inline message "Enter a glucose value." under the field; the field is marked as an error and the message is announced.
- Text that is not a number: inline message "Enter a number."
- A number that is zero or negative: inline message "Enter a value greater than 0."
- Storage failure: a short generic banner "Couldn't save. The value is still in the field." above the list. The entered value, date, and time are kept, the Save button is enabled again, and a second Save is a new action with a new trace reference. No technical detail, no value, and no advice is shown.
- List load failure: a generic banner "Couldn't load readings." with a "Try again" action. The input is untouched. Retrying starts a new load attempt and a new trace reference.
- A storage failure is logged by the diary entry service as `diary.glucose_write_failed` with the trace reference (a technical reference code used only in logs); the screen does not log it again. A list load failure is logged by the screen as `ui.manual_glucose_list_failed` with its trace reference. Both records contain the redacted error (the error type with messages removed), and neither contains the glucose value, the event time, or any other health data. The user sees a generic message, not the log.
- Inline errors use text plus the error color and border; they never rely on color alone. An out-of-range value is **not** an error state and is never shown in red or with alarm wording.

**Success**

- A saved reading appears in its place in the newest-first list when the storage observation emits; the list is not optimistically duplicated.
- The value field clears, the date and time reset to "now", and a brief "Reading saved" confirmation is announced.
- A saved out-of-range reading appears like any other reading and carries the neutral "Outside usual range" marker.
- Saving the same value twice creates two readings; the screen does not deduplicate manual entries in EP01.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions and dismissal |
| :--- | :--- | :--- | :--- |
| Out-of-range confirmation | After Save, when the diary service reports that the value is outside the usual range and has not been confirmed | Title "Outside usual range"; message "Value is outside the usual range 30–500 mg/dL. Save anyway?" with the formatted range in the current display unit (for example "30–500 mg/dL"; the mmol/L equivalent is "1.7–27.7 mmol/L") | "Save anyway" saves the reading with the same trace reference. "Cancel", the back gesture, or a tap outside the dialog dismisses it, writes nothing, and keeps the entered value and time. Wording and styling are neutral: no red, no alarm icon, no "dangerous", no "error", and no advice. |
| Date picker | Tapping the "Date" button | A Material 3 date picker titled "Select date", starting on the currently selected date | "OK" applies the date; "Cancel" or dismissal keeps the previous date. Both actions are at least 48 dp. |
| Time picker | Tapping the "Time" button | A Material 3 time picker titled "Select time", starting on the currently selected time | "OK" applies the time; "Cancel" or dismissal keeps the previous time. Both actions are at least 48 dp. |

There are no destructive dialogs in EP01: no delete, no discard-changes prompt, and no "are you sure" on back. The out-of-range dialog is the only confirmation, and it confirms a save, not a deletion.

## 5. Navigation

- **Inbound:** the single launcher activity opens this screen. No arguments, no deep link, no notification route, and no other destination in EP01.
- **Outbound:** none. Save keeps the user on this screen. Back exits the app (the platform default for the only screen) or, when a dialog is open, dismisses that dialog as Cancel.
- **State preservation:** the screen state holder survives a configuration change, so the entered value, selected date and time, inline error, and open dialog are kept across rotation. The list reloads from storage and the saved readings survive. On process death, unsaved input is not restored and no partial reading exists; a completed save is already durable.
- **No hidden navigation:** the screen does not navigate to settings, history, or a chart in EP01. Those destinations arrive in later tasks, and none of them is reachable from this screen now.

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
| `manual_glucose_date_label` | Date | Дата | Date button |
| `manual_glucose_time_label` | Time | Время | Time button |
| `common_save` | Save | Сохранить | Primary action |
| `common_cancel` | Cancel | Отмена | Dialog dismissal |
| `common_ok` | OK | ОК | Picker confirmation |
| `common_retry` | Try again | Повторить | List-load retry |
| `manual_glucose_error_required` | Enter a glucose value. | Введите значение глюкозы. | Empty field |
| `manual_glucose_error_not_a_number` | Enter a number. | Введите число. | Parse failure |
| `manual_glucose_error_not_positive` | Enter a value greater than 0. | Введите значение больше 0. | Zero or negative |
| `manual_glucose_out_of_range_title` | Outside usual range | Вне обычного диапазона | Dialog title; neutral wording |
| `manual_glucose_out_of_range_message` | Value is outside the usual range %1$s. Save anyway? | Значение вне обычного диапазона %1$s. Всё равно сохранить? | `%1$s` is the whole formatted range, e.g. "30–500 mg/dL" or "1.7–27.7 mmol/L" |
| `manual_glucose_out_of_range_confirm` | Save anyway | Всё равно сохранить | Confirmation button; not a recommendation |
| `manual_glucose_out_of_range_marker` | Outside usual range | Вне обычного диапазона | Neutral row marker; text, not color |
| `manual_glucose_out_of_range_marker_content_description` | This reading is outside the usual range. | Это измерение вне обычного диапазона. | Spoken description of the marker; no interpretation |
| `manual_glucose_empty_title` | No readings yet | Пока нет измерений | Empty list |
| `manual_glucose_empty_body` | Enter your first glucose value above. | Введите первое значение глюкозы выше. | Empty list |
| `manual_glucose_list_heading` | Saved readings | Сохранённые измерения | List heading; the list is unbounded in EP01 |
| `manual_glucose_loading` | Loading readings… | Загрузка измерений… | Initial list load |
| `manual_glucose_list_error` | Couldn't load readings. | Не удалось загрузить измерения. | Generic; no technical detail |
| `manual_glucose_save_error` | Couldn't save. The value is still in the field. | Не удалось сохранить. Значение осталось в поле. | Generic; input preserved |
| `manual_glucose_saved` | Reading saved | Измерение сохранено | Brief confirmation |
| `manual_glucose_saving` | Saving… | Сохранение… | Save-button progress |
| `manual_glucose_date_picker_title` | Select date | Выберите дату | Date picker |
| `manual_glucose_time_picker_title` | Select time | Выберите время | Time picker |

No sentence is assembled by concatenating resources: the out-of-range sentence is one resource with placeholders, and the range is formatted as a value before it is passed in.

## 7. Accessibility

- **Content descriptions:** every control has a visible text label, so there are no unlabelled icon buttons. The out-of-range marker is text and also carries the spoken description "This reading is outside the usual range." The reading row merges its descendants, so TalkBack reads the value, unit, date/time, and marker in one pass.
- **Touch targets:** the Save button, Date and Time buttons, every dialog action, and the list retry action are at least 48 dp in both dimensions. The reading row is not interactive and does not pretend to be a button.
- **Dynamic text and layout:** at font scale 1.5 and 2.0 the fields, labels, dialog text, and list rows wrap and grow instead of clipping. No fixed text height is used. The list scrolls; the input area stays reachable on a narrow viewport.
- **Contrast and semantics:** text and essential borders meet WCAG AA in the light and dark Material 3 schemes. The screen title and "Saved readings" are headings in the focus order. Focus order is value field, Date, Time, Save, then the list.
- **Errors and announcements:** inline validation messages are announced by the screen reader (a polite live region), are linked to the field, and do not steal focus. A storage or list failure is announced as a live-region banner and has a visible retry action. "Saving…" and "Reading saved" are announced without moving focus.
- **Color independence:** the out-of-range marker is a neutral text label with a border, not a colored dot. Validation errors use text plus a border, not color alone. No state is communicated only by color.
- **Dialog behavior:** the out-of-range dialog traps focus, has a clear title, starts with focus on the dialog content rather than an action, and returns focus to Save when dismissed. Back dismisses it as Cancel. Picker actions are at least 48 dp and reachable with TalkBack.
- **Keyboard:** the value field opens a numeric keyboard that allows a decimal separator, and its keyboard action is Done. Date and Time open pickers instead of free-text editing, so no malformed date string is possible. No action requires a long press.

## 8. Edition and Level of Every Element

| UI element / slot | Level | Edition | Owner module | Notes / safety constraint |
| :--- | :---: | :---: | :--- | :--- |
| Screen, title, value field, date and time buttons | A | `store + full` | `:ui-core` | Shared Level A screen; no interpretation of the value. |
| Out-of-range confirmation dialog and neutral marker | A | `store + full` | `:ui-core` | Neutral wording and styling; no red, no alarm, no clinical advice; writes only after confirmation. |
| Reading list and newest-first display order | A | `store + full` | `:ui-core` | Reads through the diary observation; UI sorts for display; storage order unchanged. |
| Save action, trace reference, logger event codes | A | `store + full` | `:ui-core` / `:core:common` / `:diary` | One trace reference per save; the diary service logs `diary.glucose_write_failed`, the screen logs `ui.manual_glucose_list_failed`; never health data. |
| `en` and `ru` string resources | A | `store + full` | `:ui-core` | All copy in both locales; no hardcoded user-facing string. |
| Display-unit formatting and locale resolution | A | `store + full` | `:ui-core` / `:core:domain` | mg/dL default; mmol/L formatting through the domain display unit; no unit switch on this screen in EP01. |
| Date/time storage as an exact UTC instant plus UTC offset | A | `store + full` | `:core:domain` / `:ui-core` | Time defaults to now and is editable; edited values use the offset in effect at the selected local date/time, converted by the T10.1 time-zone converter. |
| Level B target lines, delta, alerts | B | `full` only | `:app-full` | Not present on this screen and not linked into `:ui-core`. |
| Level F forecast, calibration, unexplained rises | F | `full` only | `:app-full` / Level F modules | Not present on this screen; pure Level A extension slots exist elsewhere for the chart. |

The screen is entirely Level A. It has no Level B/F element, no runtime feature flag, and no edition check. A missing Level B/F feature is a build-time absence in `:app-store`, not something this screen hides.
