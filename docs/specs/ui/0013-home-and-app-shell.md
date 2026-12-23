# UI Spec 0013: Home and App Shell

- **Status:** Approved (2026-12-14)
- **Epic:** [EP02a](../../epics.md#ep02a--app-shell--diary)
- **Functional spec:** [docs/spec.md 2.3](../../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [2.5](../../spec.md#25-home-screen-and-navigation-mixed-levels-a-b-f), [3.6](../../spec.md#36-composer--level-a)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md)
- **Edition / Level:** Level A (`store` + `full`); the `full` additions listed in section 8 arrive in later epics
- **Prototype:** [UI prototype v10](prototype/README.md) — `index.html#home`, the bottom bar, and the frame of the ＋ sheet; [navigation map](navigation-map.md), [design system](design-system.md)

---

## 1. Purpose and Entry Points

- **Purpose:** the app's frame. The bottom navigation reaches every destination; Home shows at a glance the current reading, recent insulin, and the glucose chart; the ＋ composer sheet records a new event from anywhere. This spec owns the shell, Home, and the composer frame; each form inside the sheet has its own spec ([0001 Glucose](0001-manual-glucose.md), [0002 Insulin](0002-manual-insulin-logging.md), 0003 Meal (`docs/specs/ui/0003-manual-meal-logging.md`) in EP02b).
- **Entry points:** the launcher opens Home. There is no deep link in EP02a (navigation map rule 5 comes later).

**EP02a phase rules ([D125](../../journal.md))**

- Before EP03 there is no chart: Home shows the three latest records and a "Full history" button in its place (navigation map rule 3).
- The composer shows the tabs **Meal · Insulin · Glucose** in that order and opens on Meal as spec 3.6 says (meal form: [UI spec 0003](0003-manual-meal-logging.md)); the basal-reminder entry opens on Insulin, and editing an existing record opens its own tab. Activity is added with its epic ([UI spec 0018](0018-activity-band-and-manual-activity.md)). Tabs that have no form are absent, not disabled.
- The last-meal tile joins in EP02b (T04.26).
- The basal reminder card has its place on Home; its content and rules are in UI spec 0005 (`docs/specs/ui/0005-settings-and-basal-reminder.md`) (T04.16).

## 2. Fields and Validation

Home has no input fields. Its read-only elements:

| Element | Control | Content | Rules | Domain type / source |
| :--- | :--- | :--- | :--- | :--- |
| Reading header (`GlucoseHeader`) | Text block | Latest standard-visible glucose reading of any source on a card, centred, with the delta and late age under it (UI spec 0006 section 2) | No reading → "—" and "No readings yet". Stale and no-data states and source trend are in UI spec 0006 section 2; before EP03 the header showed only manual readings. The age shows on the card from 5 minutes and in the info popup at any age, so an old value never reads as current ([D164](../../journal.md)). An out-of-range manual reading shows the neutral "Outside usual range" marker from UI spec 0001. | Home read model (T04.17); formatted by the `DisplayUnit` formatter |
| Stat tile "Insulin" (`StatTile`) | Tile | Last bolus dose "4 U" and its age "22 min"; `full` adds the IOB line (UI spec 0019 section 9) | The newest non-air-shot `BOLUS` record, read on its own; basal is never shown on this tile ([D319](../../journal.md)); no bolus → "—" with no age line | Home read model (T04.17) |
| Stat tile "Meal" (EP02b) | Tile | Last meal's carbs "45 g" in whole grams, as everywhere outside the component fields: the tiles, History and the chart (T10.88) and its age "1 h 10 min"; an imported meal without carbs shows "Carbs not set" (never "0 g"); `full` adds the COB line (UI spec 0019 section 9) | No meal → "—" with no age line; a tap opens that meal (the editor, or the read-only view of an imported meal) | Home read model (T04.26) |
| Stat tile "Last 24 h" | Tile | Plain sum of logged bolus doses in the last 24 hours "12 U", secondary line "bolus", then the carbohydrate total of active meals in the same window "150 g" | Air shots and basal doses excluded (owner, [D158](../../journal.md)); a meal without carbs adds nothing ([D319](../../journal.md)); a display, not an assessment ([D118](../../journal.md)); no doses → "0 U", no meals → "0 g" | Home read model (T04.17) |
| Basal reminder slot | Card | Defined by UI spec 0005 | Shown only while a reminder is due | `BasalReminderUseCase` (T04.16) |
| Reminder extras slot | Slot | Rows supplied by `full` below the basal reminder, for example the dextrose row of [UI spec 0014](0014-level-b-basics.md) | Empty in `store` | `ChartSlots` |
| Chart card | Card | Range chips 3 h · 6 h · 24 h · 3 d, Now, Jump to date, Fullscreen, chart, readout, minimap | Replaces the EP02a latest records and Full history button from EP03; all states and controls are in UI spec 0006 section 2 | `ChartViewModel` (T10.2, T10.29, T11.10) |
| Extra tiles slot | Slot | `ChartSlots.extraTiles` | Level B/F tiles render in the tiles area after the stat tiles; the `headerTrailing` slot feeds the reading header | `:ui-full` via `ChartSlots` |

- **Ages:** "N min" below 1 hour, "N h M min" from 1 hour ("2 h" when minutes are 0); the stat tiles use the short form "N h M m" from 1 hour ([D319](../../journal.md)), counted from `Clock` and refreshed at least once a minute while Home is visible. Times in rows use the record's stored UTC offset (`ui-core/AGENTS.md`).
- **Tiles order:** Insulin, then (EP02b) Meal, then Last 24 h; `full` tiles follow in the same row (section 8).
- **Home layout:** from the top: the reading header card; the stat tiles in one row of equal-width compact tiles (label, value, secondary lines; 8 dp horizontal padding inside a tile; the value's number in the tile value style and its unit in the meta style) with the same card background; the basal reminder as a slim row while it is due; the chart card taking the remaining height, at least 160 dp ([D158](../../journal.md)). One card style, radius and spacing for all four blocks, as in the owner-approved Home mockup "D" ([D164](../../journal.md)).
- **Composer frame:** the sheet holds the title ("New entry" or "Edit"), a Cancel chip, `TypeTabs`, `TimeChip`, the form of the selected tab, and a footer with Delete (editor only) and the 56 dp Save. Only the title row and the footer are fixed: the tabs, the time chip and the form scroll together, and the meal totals line hides while the keyboard is open ([D169](../../journal.md)). The time chip and Save rules are in section 3 and UI specs 0001/0002.
- **Compact head (T10.89, D451).** The composer has no title row on a new record: the type tabs and a close button ✕ (content description "Cancel", the same action as the former Cancel) form its first row. The editor of an insulin, glucose or activity record shows the title "Edit" with the ✕ and no tabs; the meal form follows [UI spec 0003](0003-manual-meal-logging.md) section 2a "Compact form".
- **Editor actions (T10.90, D452).** In the editors of insulin, glucose and activity Delete is a bin icon button left of Save (content description "Delete") and "On chart" is a button with an icon and a caption under the form, as in the meal editor ([UI spec 0003](0003-manual-meal-logging.md) section 2a); the chips at the top are gone. The read-only view of an imported meal keeps its actions in the same style. The time chip of an editor shows its time as a new record does after a change: "13:20", with the short date on another day, so the offset buttons stay on its row at 360 dp.

**TimeChip (shared by every form)**

| Mode | Chips | Rule |
| :--- | :--- | :--- |
| New record | "Now ▾", `−30` `−10` `+10` `+30` as in the editor, and, once the time was changed, a reset icon "↺" inside the time chip in place of "▾" (T10.86) | Offsets add up from the current time ("−10" twice is 20 min earlier); "Now ▾" opens the date and time pickers; the chip shows "13:47" (with the short date before it on another day) once changed; "↺" sets the time back to now; the time is never later than now — a picked future time is clamped to now with the message "The time can't be in the future." |
| Editor | "Today 13:47 ▾", `−30` `−10` `+10` `+30` | Offsets add up from the record's saved time and keep its UTC offset (T04.14); a shift that would pass the current time is clamped to now |
| Layout (both modes) | The offset buttons form one group that never splits across lines; changing the time by them on the same day never moves them (T10.86) | The group sits on the chip's line when it fits and moves as a whole to the next line otherwise; the offset buttons use a compact padding at the 48 dp touch target so that the editor row fits on one line of a 360 dp wide screen ([T04.45](../../tasks/C04/T04.45-meal-form-acceptance-polish.md)) |

## 3. States (Empty, Loading, Error, Success)

**Empty (first run)**

- Header "—" with "No readings yet"; Insulin tile "—"; Last 24 h "0 U"; the chart card shows its no-source state from UI spec 0006 section 3 with the Data sources action.

**Loading**

- Home reads local data only. Until the first emission the header and tiles show their placeholders without a spinner; there is no full-screen loading state.

**Error**

- A failed read shows the banner "Couldn't load the diary." with "Try again" above the records; the bottom bar and ＋ stay usable. The failure is logged once as `ui.home_load_failed` with a new `TraceId` per attempt and the redacted error, never health data (ADR 0008).

**Success**

- Home updates reactively when a record is saved, edited, or deleted anywhere.
- After Save in any form the sheet closes and a snackbar "Saved" with "Undo" shows for about 5 seconds; Undo removes a new record or restores the previous values of an edited one (spec 3.6; T04.19).
- Home fits one screen without scrolling on screens of 360 × 800 dp and larger; on a shorter screen (for example 360 × 640 with the basal row) and at a system font scale where it no longer fits, Home scrolls instead of shrinking the chart below its minimum or clipping text (navigation map rule 3, D164).

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Composer sheet | ＋ in the bottom bar, a record in History or Home (editor), the basal card | Section 2 | Cancel chip, back, scrim tap, or swipe down closes it; with unsaved changes the discard dialog opens first |
| Discard changes | Closing the sheet after changing any value | Title "Discard changes?", text "What you entered won't be saved." | "Keep editing" (focused first) returns to the sheet; "Discard" closes it and writes nothing |
| Date and time pickers | "Now ▾" / time chip | Material 3 date picker, then time picker, starting on the selected time | OK applies, Cancel keeps the previous time; future instants are clamped (section 2) |

"Unsaved changes" means any field differs from the values the sheet opened with (an empty new form, or the saved record in the editor). Switching tabs in a new record keeps each tab's values until the sheet closes.

## 5. Navigation

- **Bottom bar:** `store`: Home · History · ＋ · Settings. `full`: Home · History · ＋ · Analytics · Settings (Analytics from EP05). ＋ is the centre slot and opens the sheet; it is not a destination. The selected destination uses `primaryContainer` for the indicator.
- **Destinations:** Home is the start destination. History and Settings show a placeholder screen with their title until T04.11 and T04.12 land.
- **Back:** from any destination back goes to Home; back on Home exits. With the sheet open, back closes the sheet (with the discard dialog when needed); with a dialog open, back dismisses the dialog as its safe choice.
- **Outbound from Home:** the chart card controls open their states, the fullscreen route, and the date picker; Sources opens Settings; the basal card opens the prefilled Insulin form (UI spec 0005).
- **State preservation:** the selected destination, an open sheet, its tab, and entered values survive rotation (state holders); on process death the app reopens on Home with no sheet and nothing half-saved.
- **Implementation:** navigation is Compose state owned by each app's shell; no navigation library ([ADR 0004 amendment](../../adr/0004-shared-level-a-ui-and-localization.md)).

**Planned files (D124: 500 lines main, 800 test)**

| Module | File responsibility |
| :--- | :--- |
| each app | `AppShell` (scaffold, bottom bar, destination state, back handling) |
| `:ui-core` | `BottomBar` items (Level A), `HomeScreen` layout, `GlucoseHeader`, `StatTileGrid`, `HomeChartCard` (UI spec 0006), `TimelineRow`, `HomeViewModel` + `HomeUiState` |
| `:ui-core` | `ComposerSheet` (frame, footer), `ComposerHeadContent`, `TypeTabs`, `TimeChip` + its pure offset logic, `DiscardDialog`, `ComposerViewModel` (tab, time, dirty state) |
| tests | one test file per state holder and one for the time-chip logic |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `nav_home` | Home | Главная | Bottom bar |
| `nav_history` | History | История | Bottom bar |
| `nav_settings` | Settings | Настройки | Bottom bar |
| `nav_add_content_description` | New entry | Новая запись | ＋ button |
| `home_header_no_reading` | No readings yet | Измерений пока нет | Header without data |
| `home_header_source_fingerstick` | fingerstick · %1$s ago | глюкометр · %1$s назад | `%1$s` = age |
| `home_tile_insulin` | Insulin | Инсулин | Tile label |
| `home_tile_meal` | Meal | Еда | Tile label (EP02b) |
| `home_tile_meal_carbs` | %1$s g | %1$s г | Tile value; `%1$s` = carbs with the factor |
| `home_tile_meal_content_description` | Meal, %1$s grams of carbs, %2$s | Еда, %1$s г углеводов, %2$s | Spoken Meal tile; `%2$s` = age |
| `home_tile_meal_content_description_no_meal` | Meal, no meals yet | Еда, приёмов пищи пока нет | Spoken Meal tile without a meal |
| `home_tile_insulin_24h` | Last 24 h | За 24 ч | Tile label |
| `home_tile_insulin_24h_secondary` | bolus | болюс | Tile secondary line |
| `unit_insulin_value` | %1$s U | %1$s ед | `%1$s` = dose with locale decimal separator |
| `age_minutes` | %1$d min | %1$d мин | Age below 1 h |
| `age_hours_minutes` | %1$d h %2$d min | %1$d ч %2$d мин | Age from 1 h |
| `age_hours` | %1$d h | %1$d ч | Age with 0 minutes |
| `age_hours_minutes_short` | %1$d h %2$d m | %1$d ч %2$d м | Stat tile age from 1 h ([D319](../../journal.md)) |
| `home_tile_24h_carbs` | %1$s g | %1$s г | Last 24 h tile, carbohydrate total line |
| `home_tile_age_minutes` | one: %1$d minute; other: %1$d minutes | one: %1$d минута; few: %1$d минуты; many: %1$d минут; other: %1$d минуты | Spoken age part; use `<plurals>` |
| `home_tile_age_hours` | one: %1$d hour; other: %1$d hours | one: %1$d час; few: %1$d часа; many: %1$d часов; other: %1$d часа | Spoken age part; use `<plurals>` |
| `home_tile_age_ago` | %1$s ago | %1$s назад | Spoken age; `%1$s` = minutes/hours plural |
| `home_tile_age_hours_minutes_ago` | %1$s %2$s ago | %1$s %2$s назад | Spoken age; `%1$s` = hours, `%2$s` = minutes |
| `home_tile_insulin_units` | one: %1$s unit; other: %1$s units | one: %1$s единица; few: %1$s единицы; many: %1$s единиц; other: %1$s единицы | Spoken units in tile copy; use `<plurals>` |
| `home_tile_insulin_content_description` | Insulin, %1$s, %2$s | Инсулин, %1$s, %2$s | Spoken Insulin tile; `%1$s` = units plural, `%2$s` = age |
| `home_tile_insulin_content_description_no_dose` | Insulin, no bolus doses yet | Инсулин, болюсов пока нет | Spoken Insulin tile without a bolus |
| `home_tile_insulin_24h_content_description` | Last 24 hours, %1$s of bolus insulin, %2$s grams of carbs | За 24 часа, %1$s болюсного инсулина, %2$s г углеводов | Spoken Last 24 h tile; `%1$s` = units plural, `%2$s` = carbs |
| `home_tile_insulin_24h_content_description_placeholder` | Last 24 hours, — | За 24 часа, — | Spoken Last 24 h tile before the first emission |
| `home_records_empty` | No records yet. Tap ＋ to add the first one. | Записей пока нет. Нажмите ＋, чтобы добавить первую. | EP02a empty records (replaced by the chart card) |
| `home_full_history` | Full history | Вся история | EP02a button (replaced by the chart card) |
| `home_load_error` | Couldn't load the diary. | Не удалось загрузить дневник. | Banner |
| `composer_title_edit` | Edit | Редактировать | Sheet title of an editor |
| `composer_tab_meal` | Meal | Еда | Tab (EP02b) |
| `composer_tab_insulin` | Insulin | Инсулин | Tab |
| `composer_tab_glucose` | Glucose | Глюкоза | Tab |
| `composer_time_now` | Now | Сейчас | Time chip |
| `composer_time_reset` | Set the time to now | Вернуть текущее время | Content description of the reset icon (T10.86) |
| `composer_time_earlier_content_description` | %1$d minutes earlier | на %1$d минут раньше | Offset chips; use `<plurals>` |
| `composer_time_later_content_description` | %1$d minutes later | на %1$d минут позже | Editor chips; use `<plurals>` |
| `composer_time_future_clamped` | The time can't be in the future. | Время не может быть в будущем. | Inline message |
| `composer_delete` | Delete | Удалить | Editor footer |
| `composer_saved` | Saved | Сохранено | Snackbar |
| `common_undo` | Undo | Отменить | Snackbar action |
| `composer_discard_title` | Discard changes? | Отменить изменения? | Dialog |
| `composer_discard_message` | What you entered won't be saved. | Введённое не сохранится. | Dialog |
| `composer_discard_keep` | Keep editing | Продолжить ввод | Safe choice |
| `composer_discard_confirm` | Discard | Отменить | Destructive choice |
| `common_save`, `common_cancel`, `common_ok`, `common_retry` | (existing) | (existing) | From UI spec 0001 |

## 7. Accessibility

- **Content descriptions:** ＋ "New entry"; bar items use their labels; the header is one merged node reading its `header_content_description*` string (UI spec 0006 section 6, adding "stale" in the stale state); each tile is one merged node ("Insulin, 4 units, 22 minutes ago"; "Last 24 hours, 18 units of bolus insulin"); each `TimelineRow` is one merged node opening the editor.
- **Touch targets:** bar items, chips, and rows at least 48 dp; Save 56 dp high.
- **Dynamic text:** on a 360 dp wide screen at font scale up to 1.3, in English and Russian, every tile text stays on one line in both editions ([D319](../../journal.md)); a text that does not fit its tile shrinks just enough to fit, never below its size at font scale 1.0, and keeps its wording (owner, [T10.62](../../tasks/C10/T10.62-home-iob-cob-tiles.md)); above that tiles may wrap and Home may scroll (section 3); the bottom bar keeps labels on one line and ellipsizes them.
- **Insets:** edge-to-edge per [design system 5](design-system.md#5-edge-to-edge-and-insets): the header starts below the status bar, the bottom bar sits above the navigation bar, the sheet applies `imePadding()` and keeps Save above the keyboard (this closes T10.21).
- **Semantics:** the discard dialog focuses "Keep editing" first; the snackbar is announced; the selected bar item is announced as selected; colour is never the only cue.

## 8. Edition and Level of Every Element

| UI element / slot | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Bottom bar Home · History · ＋ · Settings | A | `store + full` | `:ui-core` items, app shell | Each app builds its own bar |
| Analytics destination | B | `full` only | `:ui-full`, `:app-full` shell | EP05; absent from `store` at build time |
| Reading header with source, age, stale and no-data states | A | `store + full` | `:ui-core` | UI spec 0006 section 2 |
| Range badge, app-computed delta in the header | B | `full` only | `:ui-full` via a header parameter | EP03; not in EP02a |
| Stat tiles Insulin, Meal, Last 24 h | A | `store + full` | `:ui-core` | Meal tile from EP02b (T04.26) |
| IOB and COB lines in the Insulin and Food tiles, their info popup / TIR tile with time below range | F / B | `full` only | `:ui-full` via the tile slots and the extra-tiles parameter | UI spec 0019 section 9, UI spec 0014; absent from `store` ([D319](../../journal.md)) |
| Basal reminder slot | A | `store + full` | `:ui-core` | UI spec 0005 |
| Latest records | A | `store + full` | `:ui-core` | Replaced by the chart in EP03 |
| Composer sheet frame, tabs, time chip, discard dialog | A | `store + full` | `:ui-core` | — |
