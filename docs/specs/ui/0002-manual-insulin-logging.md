# UI Spec 0002: Manual Insulin Logging (Composer Insulin Form)

- **Status:** Approved (2026-12-14)
- **Epic:** [EP02a](../../epics.md#ep02a--app-shell--diary)
- **Functional spec:** [docs/spec.md 3.1.1](../../spec.md#311-record-fields-level-a), [3.1.3](../../spec.md#313-air-shot--priming-handling-level-a--data-hygiene), [3.1.4](../../spec.md#314-basal-insulin-and-persistent-reminder-button-level-a), [3.6](../../spec.md#36-composer--level-a)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md) (`InsulinEntryService`)
- **Edition / Level:** Level A (`store` + `full`)
- **Prototype:** [UI prototype v7](prototype/README.md) — the Insulin tab of the ＋ sheet and the insulin editor; the sheet frame, time chip, Save undo, and discard dialog are in [UI spec 0013](0013-home-and-app-shell.md)

---

## 1. Purpose and Entry Points

- **Purpose:** record a bolus or basal dose by hand with its insulin, an optional injection site and side, and (in the editor) the air-shot flag. The form records what the user did; it never suggests a dose, and nothing on it is prefilled with a dose except the basal reminder's configured standard dose, which the user can change.
- **Entry points:** ＋ (the composer opens on Insulin in EP02a, [D125](../../journal.md)); the basal reminder card (UI spec 0005), which opens the form as Basal with its scheduled insulin and standard dose; an insulin record in History or on Home opens the same form as the editor (T04.14).

## 2. Fields and Validation

| Field | Control | Default (new record) | Validation and constraints | Domain type / mapping |
| :--- | :--- | :--- | :--- | :--- |
| Dose | `ValueInput` with suffix "U", decimal keyboard, hint "0" | Empty | Required; a finite number greater than 0; decimal point or comma accepted; not rounded on input; no steppers or quick-dose chips. Errors: empty "Enter a dose.", not a number "Enter a number.", zero or negative "Enter a value greater than 0." | `InsulinUnits` |
| Type | Two chips Bolus / Basal (single select) | Bolus | Required | Insulin category of the catalog entry |
| Insulin | Chip "Fiasp ▾" opening a list of the catalog insulins of the selected type | The insulin of that type used most recently; without one, the first built-in insulin of that type in catalog order | Required; switching Type switches the insulin to that type's default | Catalog id (T04.18) |
| Injection site | Chips: Abdomen, Thigh, Arm, Not set (then custom sites from Settings, T04.12) | Not set | Optional | `InjectionSite?` (`ABDOMEN`, `THIGH`, `ARM`, or a custom value) |
| Side | Chips Left / Right, shown only when a site is selected; a second tap clears it | None | Optional; cleared when the site goes back to Not set | `InjectionSide?` |
| Air shot | Switch "Air shot (excluded from calculations)" — **editor only** | Off | A new manual record is never an air shot; the editor toggles it (spec 3.1.3) | `isAirShot` |
| Time | `TimeChip` (UI spec 0013) | Now | Never in the future | `EventTime` through the injected converter |

- **Derived values:** none. The form shows no insulin-on-board, no total, and no suggestion.
- **Submission rules:**
  - Save validates the dose first; with an error nothing is sent.
  - One Save tap is one action with one `TraceId`; the confirmation retry of the same action reuses it.
  - Save calls `InsulinEntryService` with `SourceId.MANUAL`. For a **new** record the service refuses a possible duplicate (same category and dose within 45 minutes of an existing manual or NFC dose) until the user confirms (section 4); edits are never checked.
  - While saving, the fields and Save are disabled and Save shows "Saving…".

## 3. States (Empty, Loading, Error, Success)

- **Empty:** a new form has an empty dose, Bolus, the default insulin, site Not set, and time Now. The catalog always has built-in insulins, so the insulin list is never empty.
- **Loading:** the catalog and the last-used insulin load from local storage; until they arrive the insulin chip shows "…" and Save stays enabled (validation then reports "Choose an insulin." if none is selected).
- **Error:** inline dose errors under the field (text plus error colour, announced); the missing-insulin error shows under the insulin chip and leaves the dose field unmarked; storage failure shows "Couldn't save. Your entry is still here." above the footer and keeps every value; a second Save is a new action. `InsulinEntryService` logs write failures as `diary.insulin_write_failed`; the form logs only an unexpected failure the service did not log, as `ui.insulin_save_failed`, never with the dose, time, site, or insulin.
- **Success:** the sheet closes, the "Saved" snackbar shows (Undo from T04.19), and Home and History update reactively.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Possible duplicate | The service refuses a new dose as a possible repeat | Title "Looks like a repeat"; text "Bolus 4 U at 13:20 is already recorded. Save another record?" — or "…already came from the NFC pen." for an NFC dose; category, dose, and time come from the matching record | "Don't save" (focused first) closes the dialog, writes nothing, and keeps the form; "Save" saves with the same `TraceId` and the confirmation flag. Neutral wording: no warning icon, no red, no advice |
| Insulin picker | Tapping the insulin chip | A list of the catalog insulins of the selected type, the current one checked | Selecting closes the list and sets the insulin; back or outside tap keeps the previous one |
| Discard changes, date and time pickers | — | [UI spec 0013](0013-home-and-app-shell.md) | — |

## 5. Navigation

- **Inbound:** the Insulin tab of a new sheet; the basal card (type Basal, insulin and dose from the schedule); the editor with a record id.
- **Outbound:** Save closes the sheet; Cancel, back, or swipe closes it after the discard dialog when needed; Delete (editor) is specified with History (UI spec 0004, T04.19).
- **State preservation:** entered values, the selected chips, and an open dialog survive rotation; on process death nothing is restored and no partial record exists.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:ui-core` | `InsulinForm` (layout), `InsulinDoseAndTypeSection`, `InjectionSiteSection` (site and side), `AirShotRow`, `InsulinPicker`, `DuplicateInsulinDialog`, `InsulinFormViewModel` + `InsulinFormUiState` |
| tests | state-holder tests split by concern: validation and defaults, duplicate flow, save and failure |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `insulin_dose_label` | Dose | Доза | Field label |
| `insulin_dose_content_description` | Dose, units | Доза, единиц | Field |
| `insulin_dose_hint` | 0 | 0 | Placeholder hint |
| `insulin_unit` | U | ед | Suffix |
| `insulin_type_label` | Type | Тип | Section |
| `insulin_type_bolus` | Bolus | Болюс | Chip |
| `insulin_type_basal` | Basal | Базал | Chip |
| `insulin_choose` | Choose an insulin. | Выберите инсулин. | Validation |
| `insulin_picker_title` | Insulin | Инсулин | Picker |
| `insulin_site_label` | Injection site (optional) | Место укола (необязательно) | Section |
| `insulin_site_abdomen` | Abdomen | Живот | Chip |
| `insulin_site_thigh` | Thigh | Бедро | Chip |
| `insulin_site_arm` | Arm | Плечо | Chip |
| `insulin_site_not_set` | Not set | Не указано | Chip |
| `insulin_side_label` | Side | Сторона | Section |
| `insulin_side_left` | Left | Слева | Chip |
| `insulin_side_right` | Right | Справа | Chip |
| `insulin_air_shot` | Air shot (excluded from calculations) | Air-shot (не учитывается в расчётах) | Editor switch |
| `insulin_error_required` | Enter a dose. | Введите дозу. | Inline |
| `insulin_error_not_a_number` | Enter a number. | Введите число. | Inline |
| `insulin_error_not_positive` | Enter a value greater than 0. | Введите значение больше 0. | Inline |
| `insulin_save_error` | Couldn't save. Your entry is still here. | Не удалось сохранить. Введённое сохранено в форме. | Banner |
| `insulin_saving` | Saving… | Сохранение… | Save button |
| `insulin_duplicate_title` | Looks like a repeat | Похоже на повтор | Dialog |
| `insulin_duplicate_message_recorded` | %1$s %2$s at %3$s is already recorded. Save another record? | %1$s %2$s в %3$s уже записан. Сохранить ещё одну запись? | `%1$s` type, `%2$s` dose with unit, `%3$s` time |
| `insulin_duplicate_message_nfc` | %1$s %2$s at %3$s already came from the NFC pen. Save another record? | %1$s %2$s в %3$s уже пришёл с NFC-ручки. Сохранить ещё одну запись? | Same placeholders |
| `insulin_duplicate_dont_save` | Don't save | Не сохранять | Safe choice |
| `insulin_duplicate_save` | Save | Сохранить | Confirm |

## 7. Accessibility

- **Content descriptions:** the dose field "Dose, units"; type and site chips are selectable with their state announced; the air shot is a real switch (`Role.Switch`) with its label, so TalkBack announces on/off (prototype v6 review item).
- **Touch targets:** every chip and the switch row at least 48 dp; Save 56 dp.
- **Dynamic text:** chip rows wrap; the form scrolls inside the sheet; Save stays visible above the keyboard.
- **Semantics:** inline errors are announced (live region); the duplicate dialog focuses "Don't save" first; colour is never the only cue.

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Dose, type, insulin, site, side, time | A | `store + full` | `:ui-core` | No dose suggestion of any kind |
| Air-shot switch (editor) | A | `store + full` | `:ui-core` | Data hygiene (spec 3.1.3) |
| Duplicate dialog | A | `store + full` | `:ui-core` | Neutral question, never advice |
