# UI Spec 0017: Glucose Alert Settings (`full`)

- **Status:** Draft
- **Epic:** [Later: Forecast, What-if & Predictive Alerts](../../epics.md#later-forecast-what-if--predictive-alerts)
- **Functional spec:** [spec 5.1](../../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [spec 10.3](../../spec.md#10-open-questions-for-the-next-iteration) (settled by [research 0012 Part A](../../research/0012-glucose-alerts-and-forecast-behaviour.md))
- **Module spec:** [docs/specs/0007-insights.md §5](../0007-insights.md)
- **Edition / Level:** Level B (`full` only)
- **Prototype:** pending; the next free prototype version is assigned in merge order when the prototype PR to main is opened ([D321](../../journal.md))

---

## 1. Purpose and Entry Points

- **Purpose:** the user turns the low, high and "no glucose data" alerts on or off and sets their repeat behaviour; the thresholds are the target range bounds the chart already shows ([D325](../../journal.md)). Nothing here suggests values: every option is the user's own choice.
- **Entry points:** Settings → "full only" block → "Glucose alerts" row, below "Target range" ([UI spec 0005](0005-settings-and-basal-reminder.md), [UI spec 0014](0014-level-b-basics.md)).

## 2. Fields and Validation

| Field | Control | Default | Validation & Constraints | Domain mapping |
| :--- | :--- | :--- | :--- | :--- |
| Low alert | Switch | On | — | `AlertSettings.lowEnabled` |
| Low: alert again if still low | Picker: Off, 5, 10, 15, 20, 30, 45, 60 min | 20 min | 5–60 or off | `lowRealertMinutes` |
| High alert | Switch | Off ([D326](../../journal.md)) | — | `AlertSettings.highEnabled` |
| High: alert only after | Picker: at once, 15, 30, 45, 60 min | At once | 0–60 | `highFirstAlertDelayMinutes` |
| High: alert again if still high | Picker: Off, 1 h, 2 h, 3 h | Off | 60–180 min or off | `highRealertMinutes` |
| No glucose data | Picker: Off, 15, 20, 30, 45, 60 min | 20 min | 15–60 or off (spec 5.1) | `noDataMinutes` |
| Silence all alerts | Row: "Silence for…" picker 30 min, 1, 2, 4, 6 h; while active it shows "Silenced until 14:30" and "End now" | Not silenced | at most 6 h ([D328](../../journal.md)) | `AlertSettings.silencedUntilUtcMs` |
| Alert sound | Picker: Sound and vibration, Vibration only | Sound and vibration | — | `AlertSettings.vibrationOnly` ([D328](../../journal.md)) |
| Override Do Not Disturb | Row with status ("Allowed" / "Not allowed") and an "Open settings" action | Not allowed | Opens the system notification-policy access screen; never required | Android notification-policy access |

- The low and high rows show their bound from the target range in the global unit ("below 3.9 mmol/L", "above 10.0 mmol/L"); the bound is changed only in the Target range dialog.
- The dependent pickers are hidden while their switch is off.
- **Silence** covers the low, high and no-data alerts alike; when it ends, a condition still present alerts at the next check ([T07.21](../../tasks/C07/T07.21-alert-silence-and-vibration-only.md)). Every alert can be turned off; none is forced on ([D328](../../journal.md)).
- **Lock screen:** an alert shows only the neutral title "ddiary: alert" until the phone is unlocked ([T11.51](../../tasks/C11/T11.51-alert-lock-screen-and-vibration-only.md)).
- **Saving:** every change saves at once (no Save button); `:app-full` stores the values through `LevelBSettingsStore` (SharedPreferences, [D143](../../journal.md), shared with the EP05 lead, [D322](../../journal.md)).
- **Do Not Disturb:** when access is granted after the alert channels exist, `:app-full` recreates the low and no-data channels under new ids with the bypass, because a channel's bypass cannot change after creation (research 0012 Part A).

## 3. States (Empty, Loading, Error, Success)

- **Loading:** the rows show their stored values as soon as they are read; no spinner.
- **Notifications not allowed:** a banner at the top, "Notifications are off for ddiary, so alerts can't be shown", with "Open settings".
- **Background updates off:** a banner, "Alerts need Background updates", with "Turn on" (the setting of [UI spec 0015](0015-background-widget-and-notification.md)).
- **Error:** a storage failure keeps the previous value and shows the shared save-failed message; it is logged once (ADR 0008).

## 4. Dialogs and Modals

- The pickers are single-choice dialogs with Cancel; choosing saves.

## 5. Navigation

- **Inbound:** Settings → Glucose alerts.
- **Outbound:** back to Settings; "Open settings" opens the system screens (notification settings, notification-policy access).
- **State preservation:** values are stored at once; nothing is lost on rotation or process death.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `alert_settings_title` | Glucose alerts | Оповещения о глюкозе | Row and screen title |
| `alert_settings_low` | Low alert | Оповещение о низкой | |
| `alert_settings_low_bound` | Below %1$s | Ниже %1$s | value with unit |
| `alert_settings_low_realert` | Alert again if still low | Повторить, если всё ещё низкая | |
| `alert_settings_high` | High alert | Оповещение о высокой | |
| `alert_settings_high_bound` | Above %1$s | Выше %1$s | value with unit |
| `alert_settings_high_delay` | Alert only after | Оповещать только через | |
| `alert_settings_high_realert` | Alert again if still high | Повторить, если всё ещё высокая | |
| `alert_settings_no_data` | No glucose data | Нет данных глюкозы | |
| `alert_settings_off` | Off | Выкл. | |
| `alert_settings_at_once` | At once | Сразу | |
| `alert_settings_minutes` | %1$d min | %1$d мин | |
| `alert_settings_hours` | %1$d h | %1$d ч | |
| `alert_settings_silence` | Silence alerts | Отключить оповещения | |
| `alert_settings_silenced_until` | Silenced until %1$s | Отключены до %1$s | local time |
| `alert_settings_silence_end` | End now | Включить сейчас | |
| `alert_settings_sound` | Alert sound | Звук оповещений | |
| `alert_settings_sound_on` | Sound and vibration | Звук и вибрация | |
| `alert_settings_vibration_only` | Vibration only | Только вибрация | |
| `alert_lock_screen_title` | ddiary: alert | ddiary: оповещение | Lock-screen public version, no value |
| `alert_settings_dnd` | Override Do Not Disturb | Обходить режим «Не беспокоить» | Low and no-data alerts only |
| `alert_settings_dnd_allowed` | Allowed | Разрешено | |
| `alert_settings_dnd_not_allowed` | Not allowed | Не разрешено | |
| `alert_settings_open_settings` | Open settings | Открыть настройки | |
| `alert_settings_notifications_off` | Notifications are off for ddiary, so alerts can't be shown | Уведомления ddiary выключены, оповещения не будут показаны | |
| `alert_settings_background_off` | Alerts need Background updates | Для оповещений нужны фоновые обновления | |
| `alert_settings_turn_on` | Turn on | Включить | |

*(The `ru` copy and this file's docs-check allowlist entry were approved by the owner ([D329](../../journal.md)). Level B copy lives in `:app-full` per [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md); `:ui-full` receives the texts as parameters, as for the other Level B rows.)*

## 7. Accessibility

- Switch rows announce their state; picker rows announce the current value; touch targets at least 48 dp.
- Banners use `liveRegion` polite; the DND status is text, never colour alone.
- Large font scales wrap the labels; values move under the label.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Glucose alerts row and screen | B | `full` only | `:ui-full` (UI), `:app-full` (texts, storage, system screens) | No suggested values, no dose or treatment wording |
| Alert evaluation | B | `full` only | `:insights` | [spec 0007 §5](../0007-insights.md) |

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:insights` | `AlertSettings` enable flags; `LevelBSettingsStore` alert methods appended at the end ([D322](../../journal.md)); `RunGlucoseAlertsUseCase` reads stored settings, silence ([T07.21](../../tasks/C07/T07.21-alert-silence-and-vibration-only.md)) ([T07.20](../../tasks/C07/T07.20-alert-settings-storage.md)) |
| `:app-full` | SharedPreferences alert keys, channel recreation on DND access and vibration only, lock-screen public version ([T11.51](../../tasks/C11/T11.51-alert-lock-screen-and-vibration-only.md)), texts ([T07.20](../../tasks/C07/T07.20-alert-settings-storage.md), [T10.65](../../tasks/C10/T10.65-glucose-alert-settings-screen.md)) |
| `:ui-full` | `GlucoseAlertsRow`, `GlucoseAlertSettingsScreen` ([T10.65](../../tasks/C10/T10.65-glucose-alert-settings-screen.md)) |
