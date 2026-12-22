# UI Spec 0004: History, Search, and Record Edit

- **Status:** Approved (2026-12-15)
- **Epic:** [EP02a](../../epics.md#ep02a--app-shell--diary) (imported meals, imported insulin rows, and Show on chart: EP03; manual meal rows, the meal editor, meal search, and Repeat meal: [EP02b](../../epics.md#ep02b--manual-meals))
- **Functional spec:** [docs/spec.md 4.1](../../spec.md#41-display-and-data-loading-level-a), [4.2](../../spec.md#42-search-level-a-unexplained-rise-categories-are-level-f-full-only), [4.3](../../spec.md#43-actions-on-records-level-a-unexplained-rise-edits-are-level-f-full-only), [3.1.1](../../spec.md#311-record-fields-level-a), [3.1.3](../../spec.md#313-air-shot--priming-handling-level-a--data-hygiene)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md)
- **Edition / Level:** Level A (`store` + `full`); unexplained-rise categories are Level F (`full` only, later)
- **Prototype:** [UI prototype v7](prototype/README.md) — History and the record editor (`index.html#history`); the sheet frame, time chip, Save undo, and discard dialog are in [UI spec 0013](0013-home-and-app-shell.md); the editor forms are [UI spec 0001](0001-manual-glucose.md) and [UI spec 0002](0002-manual-insulin-logging.md)

---

## 1. Purpose and Entry Points

- **Purpose:** look through what was recorded, find a record, and correct or delete it. History lists manual events and manual glucose readings only; continuous sensor readings stay on the chart ([D118](../../journal.md)). In EP02a it holds glucose readings and insulin doses; imported insulin and read-only imported meal rows join in EP03; manual meal rows and the meal editor ([UI spec 0003](0003-manual-meal-logging.md)) join in EP02b, and an imported meal then opens a read-only view with Repeat, Show on chart, and Delete.
- **Entry points:** the History item of the bottom bar; "Full history" on Home; a History row and the Home Meal tile open the record editor; an imported meal opens its read-only view (EP02b).

## 2. Fields and Validation

**History list**

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Search | Text field with a search icon, hint "Search: “basal”, “Fiasp”" | Empty | Local only; case-insensitive substring match; no network | `SearchHistoryUseCase` (T04.13) |
| Day header | Heading per local day: "Today", "Yesterday", then the date ("12 December") | — | Days follow the record's own UTC offset; empty days are not shown | Event local date |
| Air shots | Filter chip "Show air shots", present only while the loaded days or the search results hold any | Off | Records marked as air shots are hidden from the list and from search until the chip is on; the choice lasts while the app runs. Unmarked small doses are always shown (T04.76) | `InsulinRecord.isAirShot` |
| Record row | `TimelineRow` (UI spec 0013): glyph, title, subtitle, local time | — | Newest first within a day; the whole row (at least 48 dp) opens the editor; an imported meal row opens the read-only meal view (EP02b) | `HistoryRecord` |

- **What search matches in EP02a:** the event type words (bolus, basal, insulin, glucose, fingerstick, in the app language), the insulin name, and the injection site name. From EP02b also the meal word ("meal"), the meal description, and component names, matched Unicode-safe ([D125](../../journal.md), T04.25). Search covers all of history, not only the loaded 7 days.
- **Row content:**
  - Insulin: title "4 U bolus" / "14 U basal"; subtitle "Fiasp · Abdomen, left · NFC pen · air shot" — the site part reads "site not set" when there is none; the source part appears for every record that is not manual (NFC pen, Companion, later AI estimate for meals); "air shot" only for an air shot.
  - Glucose: title "124 mg/dL" in the current display unit; subtitle "Fingerstick", plus the neutral "Outside the usual range" mark from UI spec 0001 for a saved out-of-range value.
  - Meal: title "45 g carbs", or "Carbs not set" for an imported meal without carbs (never "0 g"); the subtitle is the meal text (or the component names when it is empty) followed by "×1.5" when the factor is not 1, "· 610 kcal" when `kcal` is known, and the source part for non-manual sources ("Companion"). The first photo of the meal shows as a 40 dp thumbnail before the time ("Meal photo" for screen readers); the editor shows all of them (T04.33).
- **Paging:** the first load shows the last 7 days; scrolling to the end loads the previous 7 days, until there is nothing older.

**Record editor** — the composer sheet in edit mode (navigation map rule 1): the title "Edit", the type tabs show the record's type and are disabled, and the form is the same as the new-record form, filled with the record.

| Element | Control | Rules | Mapping |
| :--- | :--- | :--- | :--- |
| Time | `TimeChip` with the editor chips −30 −10 +10 +30 (UI spec 0013) | Each tap shifts the time from its current value; never into the future; the record's UTC offset is kept | `ShiftRecordTimeUseCase` |
| Glucose fields | UI spec 0001 | Same validation as a new reading, including the out-of-range confirmation | `GlucoseEntryService` |
| Insulin fields | UI spec 0002, with the air-shot switch | Site and side can be changed or cleared; the duplicate check never runs on an edit | `InsulinEntryService` edit path, `ToggleAirShotUseCase` |
| Repeat meal (EP02b) | Chip "Repeat meal" | Opens a new meal form at the current time with the same components, factor, and duration (never the photo); an imported meal gives one "portion × 1" component from its reported grams ([D153](../../journal.md)) | spec 4.3, T04.15 |
| Show on chart (EP03) | Chip "Show on chart" | Opens Home with the chart focused on the record time; it shares one line with "Repeat meal" and wraps only when both do not fit ([T04.45](../../tasks/C04/T04.45-meal-form-acceptance-polish.md)) | spec 4.3 |
| Delete | Text button "Delete" in the footer, left of Save | Opens the delete dialog (section 4) | `DeleteRecordUseCase` (T04.19) |

- **Derived values:** none beyond the forms' own (`kcal` for meals, UI spec 0003).
- **Submission rules:** Save is enabled whenever the form is valid; saving with no change closes the sheet without writing. Save writes the edit with `SourceId` and `externalId` unchanged (an edited NFC dose is still an NFC dose), then shows "Saved" with Undo, which writes back the previous values (T04.19).

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no records at all: "No records yet. Tap ＋ to add the first one." with no search field. Search with no match: "Nothing found for “paste”" and the search field keeps its text.
- **Loading:** the first page shows a progress indicator in place of the list; loading earlier days shows a small indicator at the end of the list; the editor opens with the record already loaded from the row.
- **Error:** a failed load shows "Couldn't load the history." with Retry and keeps what is already shown; a failed edit keeps the editor open with "Couldn't save. Your entry is still here." (the forms' banner); a failed delete shows "Couldn't delete the record." and the record stays.
- **Success:** the list updates reactively after a save, an edit, a delete, or an Undo, without losing the scroll position; an edited record moves to its new day and time.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Delete record | Delete in the editor | Title "Delete record?"; text names the record and its time: "Bolus 4 U · 13:20. It disappears from History and the chart." For a record from another source the text adds "It came from the NFC pen." (or "the companion app") and that the next sync or read will not bring it back ([D135](../../journal.md)) | "Cancel" (focused first) closes the dialog; "Delete" soft-deletes, closes the editor, and shows "Record deleted" with "Undo", which restores it |
| Discard changes, date and time pickers, possible duplicate, insulin picker, out-of-range glucose | — | UI specs 0013, 0002, 0001 | The duplicate dialog never appears for an edit |

## 5. Navigation

- **Inbound:** the History destination (no arguments); the editor with a record id from a History row, a Home row, or (EP03) a chart marker.
- **Outbound:** a row opens the editor; Save, Delete, Cancel, back, or swipe close the editor back to where it was opened (with the discard dialog when there are unsaved changes); in EP03 "Show on chart" opens Home.
- **State preservation:** the search text, the scroll position, and the loaded days survive rotation and switching bottom-bar tabs; leaving History by back clears the search. The editor keeps its values and open dialog on rotation; nothing is restored after process death and no partial edit is written.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:diary` | `ObserveHistoryUseCase` (7-day pages), `SearchHistoryUseCase`, `ShiftRecordTimeUseCase`, edit paths of the entry services, `ToggleAirShotUseCase`, `DeleteRecordUseCase` and `RestoreRecordUseCase` |
| `:core:data` | the paged and search queries, update, soft-delete, and restore writes behind the ports |
| `:ui-core` | `HistoryScreen` (list layout), `HistoryDayHeader`, `HistorySearchField`, `HistoryRow` mapping to `TimelineRow`, `HistoryViewModel` + `HistoryUiState` (paging, search), the editor frame and actions on the composer, `DeleteRecordDialog`, the undo snackbar handling |
| tests | state-holder tests by concern: paging, day grouping across UTC offsets, search, edit, delete and undo; Compose UI tests for the list, empty and no-result states, the editor chips, and the delete dialog |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `history_title` | History | История | Screen heading |
| `history_search_hint` | Search: “basal”, “Fiasp” | Поиск: «базал», «Fiasp» | Field hint |
| `history_search_content_description` | Search history | Поиск по истории | Field |
| `history_today` | Today | Сегодня | Day header |
| `history_yesterday` | Yesterday | Вчера | Day header |
| `history_empty` | No records yet. Tap ＋ to add the first one. | Записей пока нет. Нажмите ＋, чтобы добавить первую. | Same copy as `home_records_empty` |
| `history_no_results` | Nothing found for “%1$s” | Ничего не найдено по «%1$s» | `%1$s` = query |
| `history_load_error` | Couldn't load the history. | Не удалось загрузить историю. | Banner with Retry |
| `history_row_bolus` | %1$s bolus | %1$s болюс | `%1$s` = dose with unit |
| `history_row_basal` | %1$s basal | %1$s базал | `%1$s` = dose with unit |
| `history_row_site_not_set` | site not set | место не указано | Subtitle part |
| `history_row_site_side` | %1$s, %2$s | %1$s, %2$s | `%1$s` site, `%2$s` side in lower case ("left") |
| `history_source_nfc` | NFC pen | NFC-ручка | Subtitle part |
| `history_source_companion` | Companion | Компаньон | Subtitle part (EP03) |
| `history_row_air_shot` | air shot | air-shot | Subtitle part |
| `history_row_fingerstick` | Fingerstick | Глюкометр | Glucose subtitle |
| `history_row_subtitle_separator` | ` · ` | ` · ` | Joins insulin subtitle parts in the order name, site, source, air shot |
| `history_row_edit_action` | Edit | Изменить | Row action label on clickable History and Home rows |
| `history_row_meal_carbs` | %1$s g carbs | %1$s г углеводов | Meal row title; `%1$s` = formatted carbs |
| `history_row_meal_factor` | ×%1$s | ×%1$s | Meal row subtitle part (EP02b) |
| `history_row_meal_kcal` | %1$s kcal | %1$s ккал | Meal row subtitle part (EP02b) |
| `history_search_type_meal` | meal | еда | Search word (EP02b, T04.25) |
| `history_row_carbs_not_set` | Carbs not set | Углеводы не указаны | Meal row without carbs (EP02b/EP03) |
| `history_search_type_bolus`, `history_search_type_basal`, `history_search_type_insulin`, `history_search_type_glucose`, `history_search_type_fingerstick` | bolus, basal, insulin, glucose, fingerstick | болюс, базал, инсулин, глюкоза, глюкометр | Words search matches for each type, in the app language |
| `editor_repeat_meal` | Repeat meal | Повторить еду | EP02b |
| `editor_show_on_chart` | Show on chart | Показать на графике | EP03 |
| `delete_title` | Delete record? | Удалить запись? | Dialog |
| `delete_record_insulin` | %1$s %2$s | %1$s %2$s | Insulin record name in the delete dialog ("Bolus 4 U"); `%1$s` type ("Bolus"), `%2$s` dose with unit ("4 U") |
| `delete_record_meal` | Meal, %1$s g carbs | Еда, %1$s г углеводов | Meal record name in the delete dialog ("Meal, 45 g carbs"); `%1$s` whole-gram total carbs |
| `delete_record_meal_no_carbs` | Meal | Еда | Meal record name for an imported meal without carbs (never "0 g") |
| `delete_message` | %1$s · %2$s. It disappears from History and the chart. | %1$s · %2$s. Запись исчезнет из истории и графика. | `%1$s` record ("Bolus 4 U"), `%2$s` time |
| `delete_message_source_nfc` | It came from the NFC pen and won't come back on the next read. | Она пришла с NFC-ручки и не вернётся при следующем считывании. | Appended for an NFC record (D135) |
| `delete_message_source_companion` | It came from the companion app and won't come back on the next sync. | Она пришла из приложения-компаньона и не вернётся при следующей синхронизации. | Appended for a companion record (EP03, D135) |
| `delete_confirm` | Delete | Удалить | Destructive choice |
| `delete_done` | Record deleted | Запись удалена | Snackbar |
| `delete_error` | Couldn't delete the record. | Не удалось удалить запись. | Banner |
| `composer_title_edit`, `composer_delete`, `composer_saved`, `common_undo`, `common_cancel`, `common_retry` | (existing) | (existing) | UI specs 0013 and 0001 |

## 7. Accessibility

- **Content descriptions:** each row is one merged node read as title, subtitle, and time ("4 units bolus, Fiasp, abdomen, left, NFC pen, 13:20"), with the action "Edit"; day headers are headings; the search field has its label.
- **Touch targets:** rows, editor chips, Delete, and dialog buttons at least 48 dp; Save 56 dp.
- **Dynamic text:** rows grow in height and wrap the subtitle instead of truncating it; the list scrolls; at font scale 2 the editor chips wrap.
- **Semantics:** the no-result and error messages are announced (live region); the delete dialog focuses "Cancel" first; the out-of-range mark, the source, and the air shot are text, never colour alone.

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| History list, day headers, rows, paging | A | `store + full` | `:ui-core` | Manual records and imported meals (D118); imported meals open a read-only view from EP02b |
| Search | A | `store + full` | `:ui-core` | Local only |
| Record editor, time shifts, site and side edit, air-shot switch | A | `store + full` | `:ui-core` | Data hygiene; no dose suggestion |
| Delete dialog and Undo | A | `store + full` | `:ui-core` | Soft delete (T04.19) |
| Repeat meal | A | `store + full` | `:ui-core` | EP02b |
| Show on chart | A | `store + full` | `:ui-core` | EP03 |
| Unexplained-rise category in rows, search, and editor | F | `full` only | `:ui-full` | Later; never rendered in `store` |
