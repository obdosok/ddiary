# UI Spec 0005: Settings (Level A) and the Basal Reminder

- **Status:** Approved (2026-12-15)
- **Epic:** [EP02a](../../epics.md#ep02a--app-shell--diary) (Food favourites: EP02b; data sources: EP03; AI: EP04; `full` rows: EP05)
- **Functional spec:** [docs/spec.md 5.1](../../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [5.2](../../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f), [3.1.1](../../spec.md#311-record-fields-level-a), [3.1.4](../../spec.md#314-basal-insulin-and-persistent-reminder-button-level-a)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md)
- **Edition / Level:** Level A (`store` + `full`); target range, alerts, profile, and model are Level B/F (`full` only, EP05)
- **Prototype:** [UI prototype v10](prototype/README.md) — Settings (`index.html#settings`, medium fidelity) and the basal card on Home

---

## 1. Purpose and Entry Points

- **Purpose:** set how the app shows glucose, which insulins and injection sites the forms offer, and the basal schedule behind the Home reminder; and remind the user to log a scheduled basal dose. Nothing here suggests or calculates a dose: the reminder's dose is the one the user typed into the schedule.
- **Entry points:** the Settings item of the bottom bar. The basal reminder card appears on Home (UI spec 0013, section "Basal reminder slot").

## 2. Fields and Validation

**Settings start screen** (T10.84, layout approved by the owner, [D446](../../journal.md)) — a short list of three groups; every row has an icon, a title, a one-line summary of what is set now, and a chevron, and opens its own screen. A group is a heading and one rounded card with its rows. A section with a single entry opens that entry's screen directly.

| Group | Row | Summary | Opens |
| :--- | :--- | :--- | :--- |
| Diabetes | Insulins | First two insulin names, basal time when set | Section "Insulins": catalog, basal schedule, injection sites; group "Pen": the pens and the air-shot window |
| Diabetes | Range and alerts (`full`) | Target range, which alerts are on | Section: target range, glucose alerts |
| Diabetes | Forecast and model (`full`) | The existing model summary | The model parameters screen |
| Diabetes | Food and AI | The existing AI summary | `store`: the AI screen; `full`: section with the AI row and the dextrose tablet ([UI spec 0014](0014-level-b-basics.md)) |
| Data | Data sources | Names of the sources in use | Section: group "Glucose": direct sensor (`full`), companion, calibration (`full`); group "Activity and sleep": Health Connect |
| Data | Background, widget and watch | On or off, and what is not allowed | Section with the background rows |
| App | Display and language | Unit and language | Section: units, language |
| App | About ddiary | Version | Section: About, error log |

- **Warning:** when a background update or a glucose alert is on but notifications are not allowed, a warning card above the groups says that notifications are off and alerts will not arrive (`store`: that the reading is not shown), with one button that opens the same system screen as the existing row. It is the only warning on this screen.
- **Extension:** `:ui-core` owns the start screen and the Level A sections; `:ui-full` supplies its rows through slots, so `store` shows no empty group and no hint of a missing row.
- Back from a section returns to the start screen at its scroll position, back from a deeper screen to its section. No setting, default or stored value changes with this layout.

**Settings rows** — the rows inside the sections; one file per section, one file per section (D124). EP02a implements General and Insulins; the other headings are listed with their epic so the order is fixed.

| Section | Row | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- | :--- |
| General | Glucose units | Segmented button mg/dL · mmol/L | mg/dL | Applies live everywhere (header, rows, forms, chart) from the observed setting; stored values never change (`1 mmol/L = 18.0182 mg/dL`, `GlucoseValue`) | `DisplayUnit` in `user_settings` |
| General | Language | Row showing the current app language; tap opens the system per-app language screen (Android 13+); below Android 13 the row reads "Uses the phone language" and is not clickable | System language | No in-app language switch ([D125](../../journal.md)) | `localeConfig` resource |
| Insulins | Catalog | Row "Catalog" with a summary ("Fiasp, Tresiba + 8"); opens the catalog screen | Built-ins (T04.18) | See below | `insulin_catalog` |
| Insulins | Basal schedule | Row with a summary ("1× a day · 15:00 · 14 U" or "Off"); opens the schedule screen | Off | See below | `basal_schedule` (T04.16) |
| Insulins | Injection sites | Row with a summary ("Abdomen, thigh, arm"); opens the sites screen | Built-ins | See below | `injection_site` (T04.12) |
| Food (EP02b) | Favourites | Row with the count | — | Specified with the meal form | — |
| Data sources (EP03) | Local companion · later Nightscout, xDrip+, Health Connect | Status rows | — | Specified in EP03, including source health ("not responding for 3 h") | — |
| Data sources (NFC Smart Pen) | NFC pens; Insulins → Air-shot window | List and segmented control | — | [UI spec 0009](0009-nfc-pen-scan-flow.md) | `nfc_pen`, `user_settings` |
| AI (EP04) | Provider and own key | Row "AI" with a summary ("Anthropic · key saved" or "Not set up") opening the AI screen | Not set up | [Section 9](#9-ai-ep04) | T10.39 |
| `full` only (EP05) | Target range, alerts (B) · profile and model (F) | Rows | — | Rendered only in `full`, from `:ui-full` | — |
| Other | About | Row "About ddiary" opening the version and the disclaimer "Not a medical device." | — | Level A; from EP02a | — |
| Other | Error log | Row "Error log" after About, opening the log screen | — | Level A; [section 10](#10-error-log) | — |

**Insulin catalog screen**

- Two groups, Bolus and Basal, each in catalog order; a built-in row shows its name and the manufacturer timings as stored ("~5 min · 30–90 min · 3–5 h", or nothing for basal), and cannot be edited or removed.
- "Add insulin" opens a form: name (required, 1–40 characters, unique in the catalog, case-insensitive), type Bolus / Basal (required), and optional onset, peak, and duration as free text exactly as the user writes them (like the built-ins; no parsing, no calculation in Level A).
- A custom insulin can be edited (name, timings; not its type once a dose uses it) and **hidden**: a hidden insulin leaves the pickers but stays on its records; a custom insulin is never deleted, so no record loses its insulin.

**Injection sites screen**

- Built-ins Abdomen, Thigh, Arm (cannot be removed). "Add site" takes a name (required, 1–40 characters, unique), for example "Abdomen, lipodystrophy zone"; a custom site can be renamed or hidden like a custom insulin and then appears after the built-ins in the Insulin form's site chips.
- **Default site for NFC imports:** a row with Not set (default) or one of the sites; it is applied only to NFC-imported doses (EP04) and never to manual records (spec 3.1.1).
- Sides stay a separate optional field in the form (Left / Right); sites carry no side.

**Basal schedule screen**

| Field | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Frequency | Chips Off · 1× a day · 2× a day | Off | Off removes the reminder | Schedule frequency |
| Dose N time | Time picker per scheduled dose | 1×: none; the user sets it | Required when frequency is not Off; with 2× the two times differ by at least 2 hours | Local time of day |
| Insulin | Chip opening the basal insulins of the catalog | The most recently used basal insulin, else the first built-in basal | Required | Catalog id |
| Standard dose | `ValueInput` "U", per scheduled dose | Empty | Required; a finite number greater than 0; not rounded | `InsulinUnits` |

- **Derived values:** none. The schedule stores what the user typed; the app never proposes a dose or a time.
- **Submission rules:** Save on the schedule screen is enabled when the fields are valid; the reminder state follows the saved schedule at once.

**Basal reminder card (Home)**

- **When it shows:** for each scheduled dose, from 1 hour before its time until a basal dose from any source (manual, NFC or imported, not an air shot) is logged within that window; the window ends when the next scheduled dose's window opens. No snooze and no dismiss ([D118](../../journal.md)). There is no system notification in EP02a ([D125](../../journal.md)).
- **Content:** one slim row on Home: a clock icon (warning colour once the time has passed), "Basal at 15:00" then "Tresiba · 14 U · in 25 min", which after the time becomes "… · 10 min ago", wrapping to a second line only at large font scales; a text button "Add" at the end ([D164](../../journal.md)).
- **Action:** "Add" opens the composer on the Insulin form prefilled with Basal, the scheduled insulin, the standard dose, and time Now; every field stays editable and nothing is saved until the user taps Save. The duplicate check applies as for any new record.
- **Confirmed state:** once a matching basal dose is logged, the card disappears; the Insulin tile and the latest records show the dose (prototype v7).

## 3. States (Empty, Loading, Error, Success)

- **Empty (first run):** units mg/dL, language from the phone, the built-in insulins and sites, the basal schedule Off, and no reminder card. The Basal schedule row reads "Off · Set up a reminder".
- **Loading:** settings load from local storage; rows show their last known values and never a spinner longer than the first frame; a sub-screen opens with its data already loaded.
- **Error:** a failed setting write keeps the previous value, shows "Couldn't save the setting." and logs a fixed event code without values; a failed schedule save keeps the form with "Couldn't save. Your entry is still here."; validation errors are inline (name required, name already used, dose required, times too close).
- **Success:** changes apply at once and everywhere (the unit switch redraws Home and History; a new insulin or site appears in the forms; a saved schedule updates the card); a language change from the system screen recreates the app UI in the new language, Home and History included.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Hide insulin / Hide site | "Hide" on a custom insulin or site | "Hide “Lantus pen 2”? It leaves the lists; records keep it." | "Cancel" (focused first), "Hide" |
| Basal insulin picker | Insulin chip on the schedule screen | Basal insulins of the catalog, current one checked | Select sets it; back keeps the previous one |
| Time picker | A scheduled time | Material time picker in 24 h or 12 h by phone setting | OK sets it; Cancel keeps the previous one |
| Discard changes | Leaving the add-insulin, add-site, or schedule form with unsaved changes | UI spec 0013 discard dialog | As there |

## 5. Navigation

- **Inbound:** the Settings destination; sub-screens Catalog, Add or edit insulin, Injection sites, Add or edit site, Basal schedule, About.
- **Outbound:** back from a sub-screen returns to Settings, and back from an Add or edit form returns to its list (Catalog or Injection sites); Language opens the system screen; the card's "Add" opens the composer (UI spec 0002).
- **State preservation:** form values and open dialogs survive rotation; the Settings scroll position survives switching tabs; nothing partial is written on process death.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:diary` | display-unit read and update, custom insulin add, edit, and hide, custom site add, rename, and hide, NFC default site, basal schedule read and save, `BasalReminderUseCase` (reminder state from `Clock`, the schedule, and logged basal doses) |
| `:core:data` | `user_settings`, `injection_site`, `basal_schedule` tables and migrations, custom catalog rows |
| `:ui-core` | `SettingsScreen` (list), `GeneralSection` (units, language), `InsulinsSection`, `InsulinCatalogScreen`, `InsulinEditForm`, `InjectionSitesScreen`, `SiteEditForm`, `BasalScheduleScreen`, `BasalReminderCard`, `AboutScreen`, one state holder per screen |
| tests | state holders by concern (units, catalog, sites, schedule validation); `BasalReminderUseCase` window edges (exactly 1 h before, at the time, after, 2× schedule, a dose from any source counts (manual, NFC or imported), a dose logged before the window does not count, an air shot does not count); Compose UI tests for the card and each section |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `settings_title` | Settings | Настройки | Screen heading |
| `settings_group_diabetes`, `settings_group_data`, `settings_group_app` | Diabetes, Data, App | Диабет, Данные, Приложение | Start screen headings |
| `settings_range_alerts` | Range and alerts | Диапазон и оповещения | Row, `full` |
| `settings_forecast_model` | Forecast and model | Прогноз и модель | Row, `full` |
| `settings_food_ai` | Food and AI | Еда и ИИ | Row |
| `settings_background` | Background, widget and watch | Фон, виджет и часы | Row |
| `settings_display` | Display and language | Вид и язык | Row |
| `settings_group_pen`, `settings_group_glucose`, `settings_group_activity` | Pen, Glucose, Activity and sleep | Ручка, Сахар, Активность и сон | Headings inside sections |
| `settings_warning_alerts` | Notifications are off: alerts will not arrive | Уведомления выключены: оповещения не придут | Warning, `full` |
| `settings_warning_reading` | Notifications are off: the reading is not shown | Уведомления выключены: сахар не показывается | Warning, background updates only |
| `settings_warning_action` | Turn on | Включить | Warning button |
| `settings_section_general` | General | Основное | Heading |
| `settings_section_other` | Other | Прочее | Heading |
| `settings_units` | Glucose units | Единицы глюкозы | Row |
| `settings_language` | Language | Язык | Row |
| `settings_language_system` | Uses the phone language | Как в телефоне | Below Android 13 |
| `settings_section_insulins` | Insulins | Инсулины | Heading |
| `settings_catalog` | Catalog | Каталог | Row |
| `settings_catalog_summary_two`, `settings_catalog_summary_more` | `%1$s, %2$s`, `%1$s, %2$s + %3$d` | `%1$s, %2$s`, `%1$s, %2$s + ещё %3$d` | Row summary: first two visible names and the count of the rest |
| `settings_basal_schedule` | Basal schedule | Расписание базала | Row |
| `settings_basal_off` | Off · Set up a reminder | Выключено · Настроить напоминание | Row summary |
| `settings_basal_summary_once` | 1× a day · %1$s · %2$s | 1× в день · %1$s · %2$s | `%1$s` time, `%2$s` dose with unit |
| `settings_basal_summary_twice` | 2× a day · %1$s, %2$s | 2× в день · %1$s, %2$s | Times |
| `settings_sites` | Injection sites | Места уколов | Row |
| `settings_sites_summary_separator` | `", "` | `", "` | Joins the site names in the row summary |
| `settings_about` | About ddiary | О приложении | Row |
| `settings_about_disclaimer` | Not a medical device. | Не медицинское изделие. | About screen |
| `settings_save_error` | Couldn't save the setting. | Не удалось сохранить настройку. | Banner |
| `catalog_group_bolus`, `catalog_group_basal` | Bolus, Basal | Болюс, Базал | Group headings |
| `catalog_add` | Add insulin | Добавить инсулин | Button |
| `catalog_timings_separator` | `" · "` | `" · "` | Joins stored timings |
| `catalog_name` | Name | Название | Field |
| `catalog_onset`, `catalog_peak`, `catalog_duration` | Onset (optional), Peak (optional), Duration (optional) | Начало (необязательно), Пик (необязательно), Длительность (необязательно) | Free text |
| `catalog_hide` | Hide | Скрыть | Action |
| `catalog_hide_message` | Hide “%1$s”? It leaves the lists; records keep it. | Скрыть «%1$s»? Он пропадёт из списков, записи его сохранят. | Dialog |
| `catalog_error_name_required` | Enter a name. | Введите название. | Inline |
| `catalog_error_name_taken` | This name is already in the list. | Такое название уже есть. | Inline |
| `catalog_error_name_too_long` | Use no more than 40 characters. | Не более 40 символов. | Inline |
| `catalog_error_type_required` | Choose a type. | Выберите тип. | Inline under the type chips |
| `catalog_error_type_locked` | A dose already uses this insulin, so its type can't change. | Этот инсулин уже используется в записи, поэтому его тип нельзя изменить. | Inline under the type chips |
| `sites_hide_message` | Hide “%1$s”? The site leaves the lists; records keep it. | Скрыть «%1$s»? Место пропадёт из списков, записи его сохранят. | Dialog |
| `sites_add` | Add site | Добавить место | Button |
| `sites_nfc_default` | Default site for NFC pen imports | Место по умолчанию для NFC-ручки | Row |
| `sites_nfc_default_not_set` | Not set | Не указано | Value |
| `basal_frequency_off`, `basal_frequency_once`, `basal_frequency_twice` | Off, 1× a day, 2× a day | Выключено, 1× в день, 2× в день | Chips |
| `basal_dose_time` | Time of dose %1$d | Время дозы %1$d | `%1$d` = 1 or 2 |
| `basal_standard_dose` | Standard dose | Обычная доза | Field |
| `basal_error_times_too_close` | Leave at least 2 hours between the doses. | Между дозами должно быть не меньше 2 часов. | Inline |
| `basal_card_title` | Basal at %1$s | Базал в %1$s | `%1$s` = scheduled time |
| `basal_card_due_in` | %1$s · %2$s · in %3$s | %1$s · %2$s · через %3$s | Insulin, dose with unit, age |
| `basal_card_overdue` | %1$s · %2$s · %3$s ago | %1$s · %2$s · %3$s назад | Same placeholders |
| `basal_card_add` | Add | Добавить | Button |
| `insulin_choose`, `insulin_error_required`, `insulin_error_not_positive`, `unit_insulin_value`, `age_minutes`, `common_save`, `common_cancel` | (existing) | (existing) | UI specs 0002, 0013, 0001 |

## 7. Accessibility

- **Content descriptions:** the units control is a segmented button with its selected state announced; each Settings row reads its label and value ("Basal schedule, 1 time a day, 15:00, 14 units"); the card is one merged node ("Basal at 15:00, Tresiba, 14 units as scheduled, in 25 minutes") with the action "Add basal dose".
- **Touch targets:** rows, chips, and the card button at least 48 dp; Save 56 dp.
- **Dynamic text:** rows wrap their value under the label at large font scales; the card grows in height and never truncates the time.
- **Semantics:** section headings are headings; inline errors are announced (live region); the overdue line uses words ("ago"), never colour alone; the card has no urgent styling beyond the reminder colour of the design system.

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Units, language, About and disclaimer | A | `store + full` | `:ui-core` | |
| Insulin catalog, custom insulins, injection sites, NFC default site | A | `store + full` | `:ui-core` | Timings are stored text, never computed in Level A |
| Basal schedule and reminder card | A | `store + full` | `:ui-core` | User-entered dose only; no recommendation; no snooze |
| Food favourites, data sources, AI | A | `store + full` | `:ui-core` | EP02b, EP03, EP04 |
| Target range, alerts | B | `full` only | `:ui-full` | EP03 (range); alerts: Forecast, What-if & Predictive Alerts ([D190](../../journal.md)) |
| Profile, model parameters, personal insulin timings | F | `full` only | `:ui-full` | EP05 and later |

## 9. AI (EP04)

- **Status:** Implemented in [T10.39](../../tasks/C10/T10.39-ai-settings-and-consent.md) (2026-12-18); the owner approved the EP04 plan and the canvas (artboards 5 and 6, [D177](../../journal.md), [D181](../../journal.md)); phone acceptance closes EP04.
- **Rules:** Level A, `store + full`, `:ui-core`; the key is stored only through `SecureSecretStore` (Android Keystore) and never shown again; consent names the provider and its host before the first request (spec 7.4, research 0002).
- **Behaviour:** one Save stores the provider, its base URL (a preset's URL, or the trimmed custom `https://` URL; plain `http` is refused and Save stays off), the trimmed model, and the key if one was typed; the key is stored first, and a failure of either shows "Couldn't save the setting." with one event code and no value. After a save the key field is gone: only "Key saved" with Replace and Remove remains (an empty Replace keeps the old key). Removing the key does not remove consent, and withdrawing consent does not remove the key. The consent host is the lower-case host of the base URL; availability is `NotSetUp` (no provider, https URL, model or key), `NeedsConsent(provider, host)` (no consent for the current host), or `Ready`. A custom provider is named by its host in the consent dialog and the consent row.
- **Where:** the Settings list shows an "AI" group (after Data sources, before `full`-only rows and Other) whose row reads "Not set up" or "%1$s · key saved".

| Field | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Provider | Segmented list OpenAI · Anthropic · Google Gemini · Custom | None | A preset fills its OpenAI-compatible base URL | `llm_provider` |
| Base URL | Text field, Custom only | Empty | Required for Custom; must start with `https://`; trimmed | `llm_base_url` |
| Model | Text field, hint "Model name from your provider" | Empty | Required; trimmed; the app suggests no model | `llm_model` |
| Key | Password field; after save "Key saved" with Replace and Remove | Empty | Required to use AI; never displayed, logged, or exported | `SecureSecretStore` |
| Consent | Row "Sending meals to %1$s" with "Withdraw consent" | Not given | Given in the consent dialog; a host change asks again | `llm_consent_host`, `llm_consent_at_ms` |

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Consent | First AI request, or a request after the host changed | "Send this meal to %1$s?" and "The meal's photo and text go to %1$s (%2$s) with your own key. Glucose, insulin, and personal data are never sent. Estimates can be wrong: check them before saving." | Agree / Not now |
| Remove key | Remove | "Remove the saved key? AI estimates stop until you add a key." | Remove / Cancel |

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `settings_ai` | AI | ИИ | Row |
| `settings_ai_not_set_up` | Not set up | Не настроено | Row summary |
| `settings_ai_summary` | %1$s · key saved | %1$s · ключ сохранён | Row summary |
| `ai_settings_provider` | Provider | Провайдер | Field |
| `ai_settings_custom` | Custom | Свой | Provider |
| `ai_settings_base_url` | Base URL | Адрес API | Field |
| `ai_settings_https_only` | Use an https:// address. | Укажите адрес https://. | Error |
| `ai_settings_model` | Model | Модель | Field |
| `ai_settings_model_hint` | Model name from your provider | Название модели у провайдера | Hint |
| `ai_settings_key` | Your API key | Ваш ключ API | Field |
| `ai_settings_key_saved` | Key saved | Ключ сохранён | State |
| `ai_settings_key_replace` / `_remove` | Replace / Remove | Заменить / Удалить | Actions |
| `ai_settings_key_remove_body` | Remove the saved key? AI estimates stop until you add a key. | Удалить сохранённый ключ? Оценка ИИ не будет работать, пока вы не добавите ключ. | Dialog |
| `ai_settings_consent` | Sending meals to %1$s | Отправка еды в %1$s | Row |
| `ai_settings_consent_none` | Not given: asked before the first AI estimate | Не дано: спросим перед первой оценкой ИИ | Row, no consent for the saved host |
| `ai_settings_consent_withdraw` | Withdraw consent | Отозвать согласие | Action |
| `ai_consent_title` | Send this meal to %1$s? | Отправить эту еду в %1$s? | Dialog |
| `ai_consent_body` | The meal's photo and text go to %1$s (%2$s) with your own key. Glucose, insulin, and personal data are never sent. Estimates can be wrong: check them before saving. | Фото и текст этой еды уйдут в %1$s (%2$s) с вашим ключом. Глюкоза, инсулин и личные данные не отправляются. Оценка может ошибаться — проверьте её перед сохранением. | Dialog |
| `ai_consent_agree` / `_not_now` | Agree / Not now | Согласен / Не сейчас | Dialog |

## 10. Error Log

- **Status:** Implemented in [T11.26](../../tasks/C11/T11.26-manual-log-export.md) (2026-12-19, owner, [D215](../../journal.md)); Level A, `store + full`, `:ui-core` screen over a port that `:platform:logging` implements.
- **Purpose:** the owner sees what failed on the phone without `adb`. The log holds only fixed event codes, error type names and redacted stack traces ([ADR 0008](../../adr/0008-error-logging-foundation.md)): no glucose, doses, meal text, keys or tokens.
- **Screen:** title "Error log" and a "Share" action; back returns to Settings as on the other sub-screens. Two filter chips, "Problems" (`WARN` and `ERROR`, the default) and "All". The list shows the newest 500 records of the kept files (14 days or 5 MB), newest first. A row shows the local date and time with seconds, the level ("Error", "Warning", "Info", "Debug"), the event code in a monospace font, "×%1$d" when the record stands for repeats, and the error type when there is one.
- **Details:** tapping a row expands it: the trace ID, the stack trace (monospace, selectable text) and "Show this trace", which replaces the filter with the records of that trace ID (a chip "Trace %1$s" with a clear button restores the previous filter).
- **States:** loading starts each time the screen opens (never at app start), one read at a time, and reads the files off the main thread after the logger's pending repeat record is flushed, so the newest record is there; empty: "No entries."; a read failure: "Couldn't read the log." with "Try again", logged once as `ui.log_read_failed`; a malformed line is skipped.
- **Share:** only on the user's tap, never automatic. It writes the kept log lines, oldest first, as one plain-text file `ddiary-log-<yyyyMMdd-HHmm>.txt` in the app cache (`log-export/`, replaced by the next export and removed on the next app start) and opens the system share sheet through the app's FileProvider; nothing is sent by the app itself. A failure shows "Couldn't prepare the log file." and logs `ui.log_export_failed`.

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `settings_error_log` | Error log | Журнал ошибок | Row and screen title |
| `error_log_filter_problems` / `_all` | Problems / All | Проблемы / Все | Chips |
| `error_log_level_error` / `_warn` / `_info` / `_debug` | Error / Warning / Info / Debug | Ошибка / Предупреждение / Инфо / Отладка | Level |
| `error_log_repeat` | ×%1$d | ×%1$d | Repeats |
| `error_log_trace_id` | Trace ID | ID цепочки | Details |
| `error_log_show_trace` | Show this trace | Показать цепочку | Details action |
| `error_log_trace_chip` | Trace %1$s | Цепочка %1$s | Chip, first 8 characters |
| `error_log_trace_clear` | Clear trace filter | Сбросить фильтр цепочки | Chip clear icon description |
| `error_log_empty` | No entries. | Записей нет. | Empty |
| `error_log_read_failed` | Couldn't read the log. | Не удалось прочитать журнал. | Error, with the shared retry action |
| `error_log_share` | Share | Поделиться | Action |
| `error_log_export_failed` | Couldn't prepare the log file. | Не удалось подготовить файл журнала. | Error |
