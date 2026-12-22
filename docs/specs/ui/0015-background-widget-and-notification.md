# UI Spec 0015: Background Updates, Ongoing Notification and Home-Screen Widget

- **Status:** Approved (2026-12-19)
- **Epic:** [Later: Widget & Watch Server](../../epics.md#later-widget--watch-server)
- **Functional spec:** [docs/spec.md 2.2](../../spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [8.1](../../spec.md#81-android-widget-mixed-levels-a-b-f)
- **Module spec:** [ADR 0009](../../adr/0009-background-service-and-tick.md) (`:platform:background`), [docs/specs/0006-ui-core.md](../0006-ui-core.md)
- **Edition / Level:** Level A (`store` + `full`); the Level B additions in Section 2 are `full` only and come from `:app-full`
- **Prototype:** the owner approved the widget and notification mockups in the planning conversation (2026-12-19, [D194](../../journal.md)): widget 4×2 with value, unit, source arrow, age and a 4-hour line; `full` adds the range band, the range colour on the value and the app-computed delta; the notification shows "142 mg/dL ↗ · 12:05" over the source line

---

## 1. Purpose and Entry Points

- **Purpose:** see the latest glucose reading without opening the app, and keep the app's data current while it is closed. Display only: no interpretation in `store`, no forecast or advice in either edition.
- **Entry points:** the ongoing notification appears while "Background updates" is on; the widget is added from the launcher's widget picker; Settings → "Background updates" holds the switch and the permission rows.

## 2. Fields and Validation

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Background updates | Switch in Settings, section "Background updates", after "Data sources" | On | Turning it off stops the service and the notification at once; on starts them | User setting (Level A) |
| Notifications row | Row "Notifications" with "Allowed" or "Not allowed · Allow" | — | Android 13+ only; "Allow" asks for `POST_NOTIFICATIONS`; when refused twice it opens the app's notification settings | System state |
| Exact alarms row | Row "Exact timing" with "Allowed" or "Not allowed · Allow" | — | `store` only (`full` has `USE_EXACT_ALARM`); opens the system exact-alarm page; without it the helper reads "Updates may be late while the phone sleeps" | System state |
| Battery row | Row "Battery optimisation" with "Not optimised" or "Optimised · Change" | — | Opens the system battery-optimisation list; helper "Some phones also need Autostart turned on for ddiary in the phone's settings" | System state |
| Lock screen row | Switch "Show glucose on the lock screen" | On | Off sets the notification's lock-screen version to "ddiary · background updates" without the value | User setting (Level A) |
| Watch server row | Switch "Watch server" with the port field and a state line: "Listening on 29863", "Port 29863 is busy, retrying" or "Off" | Off, port 29863 | Port 1024–65535; a busy port is retried once a minute and never taken over; helper "For a watch face that reads 127.0.0.1 (spec 8.2)" | Device preference (D207, D218) |
| Notification title | "142 mg/dL ↗ · 12:05": value in the global unit, source trend arrow only when the source sent one, reading time | — | Stale and no-data states in Section 3; updated only when the text changes | `observeLatestReading` |
| Notification text | Source label ("Companion") and "trend from source" when an arrow is shown | — | — | Reading source |
| Widget value | Value in the global unit with the unit after it, source trend arrow, age in the corner ("3 min") | — | Same formatting and arrow as the reading header (UI spec 0006) | `observeLatestReading` |
| Widget chart | Line of the last 4 hours, hour labels at both ends, no axes | — | `IMPLAUSIBLE` readings hidden, `LO`/`HI` as at the chart's edge markers; gaps over 15 minutes break the line | `observeReadingsBetween` |
| Widget footer | Source label, "trend from source" when an arrow is shown | — | Replaced by the state line in the stale and no-data states | Reading source |
| `full`: range band | Shaded band between the target bounds behind the widget line | — | Level B, UI spec 0014 colours | `:insights` target range |
| `full`: range colour | The widget value in the low / in-range / high colour; the notification text reads "in range", "below range" or "above range" instead of the source line | — | Only for a fresh reading (at most 15 minutes old), as the Low/High badge in UI spec 0014 | `:insights` |
| `full`: app-computed delta | Signed delta after the arrow ("+4") in the widget and the notification title, and the app-computed arrow when the source sent none | — | As UI spec 0014; the spoken label says "app-computed" | `:insights` |

| `full`: forecast | The chart gains one hour to the right of a thin "now" line: dashed forecast line and soft band; the right hour label becomes the end of that hour | — | Level F. Only with a fresh reading (at most 15 minutes old) and an `OK` forecast, otherwise the 4-hour chart as before. While it is drawn the footer reads "Forecast · a picture, not advice" ("Forecast, not advice" below 180 dp wide) instead of the source label (UI spec 0016) | `:forecast` live result |
| `full`: insulin line | "IOB 1.2 · COB 24 · 4 U · 35 min" under the footer: insulin on board, carbs on board in whole grams, then the last bolus and its age within 150 minutes | — | Level F. IOB is a fact about the doses and says nothing about what to do (spec 10.12); "IOB — · COB —" when the snapshot failed, never 0; the same numbers as the Home tiles (UI spec 0019) | `:model` snapshot |

- **Widget sizes:** default 4×2; at every size from 2×2 up the widget keeps all its elements (value, unit, arrow, delta, age, chart with hour labels, footer) and scales them instead of dropping any; the chart takes all the height the other elements leave, so a taller widget gets a taller chart; below 180 dp wide the value row splits in two lines (value, arrow and delta, then unit and age) and the value text shrinks to fit; 2×1, the one size with no room for a chart, keeps only the value row (D250).
- **Tap:** a tap on the widget or the notification brings the running app to the front as the launcher icon does, never a second copy of it over the first, however often the widget is tapped (D250, T11.63).
- **Refresh:** the widget and the notification follow the background tick and every change of the latest reading; with "Background updates" off the widget updates only while the app runs.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no reading yet: the widget shows "—" and "No data yet"; the notification title reads "ddiary · waiting for data".
- **Loading:** none; the last known content stays until new data arrives.
- **Stale:** the latest non-manual reading is older than 15 minutes: the value in the muted style and "stale · 22 min" in the warning style, the line ends where the data ends (rule of UI spec 0006).
- **No data:** older than 1 hour: "—" instead of the value and "No CGM data for 3 h"; the notification keeps running.
- **Success:** the normal content in Section 2.
- **Glucose alert notifications (T11.50, `full` only):** `:app-full` posts the commands of `RunGlucoseAlertsUseCase` ([spec 0007 §6](../0007-insights.md#6-glucose-alerts-glucosealertevaluator-runglucosealertsusecase-t073)) as notifications, apart from the ongoing one. Kinds: low, high, no data, each with its own channel (`alert_low_v2`, `alert_high_v2`, `alert_no_data_v2`, high importance) and one notification id, so a repeat replaces the earlier post and sounds again, and `Clear` removes it. Title and text carry the value in the global display unit and the reading time, or the minutes without data; the persistent low alarm (T07.22) carries "Glucose below your low bound for N min" (`alert_low_persistent_title`) on the low channel under the low id; no dose or treatment wording. The "OK" action and a swipe-away both acknowledge through a non-exported receiver; a tap opens Home. Low and no data are alarm-category; high never bypasses Do Not Disturb. A channel's bypass cannot change after creation, so low and no data post to a second channel per sound setting whose id adds `_dnd` (`alert_low_v2_dnd`, `alert_no_data_v2_dnd`, `alert_low_vibrate_v2_dnd`, `alert_no_data_vibrate_v2_dnd`, bypass on, otherwise the same configuration) whenever notification-policy access is granted at post time, and to the plain channel when it is not; the notifier creates a `_dnd` channel the first time it posts to it, and no channel is ever deleted or recreated by the settings screen (the app never asks for the access here; [UI spec 0017](0017-glucose-alert-settings.md) only shows the status and opens the system screen). The alerts run in the background service, so they are off while "Background updates" is off. Without the notification permission nothing is shown: each skipped post is logged once as a warning (`alerts.post_skipped_no_permission`, code and trace id only). The notification is `VISIBILITY_PUBLIC`, so the lock screen shows the full alert, as in diapilot, with no separate public version (T11.52, [D330](../../journal.md), which supersedes the neutral version of T11.51). The sound channels play the default alarm sound with `USAGE_ALARM`, so the alert is heard when the ringer is silent. With the vibration-only setting the alerts post to three more channels (`alert_low_vibrate_v2`, `alert_high_vibrate_v2`, `alert_no_data_vibrate_v2`): no sound, vibration on with alarm usage, the same importance and the same Do Not Disturb rule. A channel's sound cannot change after creation, so all six plain channels have fixed `_v2` ids, the six earlier ids (`alert_low`, `alert_high`, `alert_no_data` and their `_vibrate` ids) are deleted at start, and the notifier picks one channel per post by the current setting, under the same notification id.
- **Error:** a failed sync changes nothing on screen; the age shows the problem. The Settings rows show the denied state with their action.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Background setup card | On Home after the first start while "Background updates" is on and any of the notification, exact-timing (`store`) or battery rows is not in its good state; at most once a day until done or dismissed | Title "Keep data current in the background"; one line per missing permission | "Set up" opens Settings → Background updates; "Not now" hides it for a day |

## 5. Navigation

- **Inbound:** a tap on the notification or the widget opens the app on Home with the chart in its default view.
- **Outbound:** the Settings rows open system pages and return to Settings.
- **State preservation:** the settings save at once; no unsaved state.

## 6. String Keys for Localization

| Key | English | Russian | Notes |
| :--- | :--- | :--- | :--- |
| `background_section` | Background updates | Фоновое обновление | Settings section and switch |
| `background_notifications` | Notifications | Уведомления | Row |
| `background_exact_timing` | Exact timing | Точное время | Row, `store` |
| `background_exact_timing_helper` | Updates may be late while the phone sleeps | Во сне телефона обновления могут опаздывать | Helper |
| `background_battery` | Battery optimisation | Оптимизация батареи | Row |
| `background_battery_helper` | Some phones also need Autostart turned on for ddiary in the phone's settings | На некоторых телефонах нужно ещё включить автозапуск ddiary в настройках телефона | Helper |
| `background_allowed` | Allowed | Разрешено | Row state |
| `background_not_allowed` | Not allowed | Не разрешено | Row state |
| `background_allow` | Allow | Разрешить | Row action |
| `background_not_optimised` | Not optimised | Не оптимизируется | Row state |
| `background_optimised` | Optimised | Оптимизируется | Row state |
| `background_change` | Change | Изменить | Row action |
| `background_lock_screen` | Show glucose on the lock screen | Показывать сахар на экране блокировки | Switch |
| `background_channel_name` | Current glucose | Текущий сахар | Notification channel |
| `alert_channel_low` | Low glucose alerts | Оповещения о низкой глюкозе | Channel name, `full` |
| `alert_channel_high` | High glucose alerts | Оповещения о высокой глюкозе | Channel name, `full` |
| `alert_channel_no_data` | No glucose data alerts | Оповещения об отсутствии данных глюкозы | Channel name, `full` |
| `alert_channel_low_vibrate` | Low glucose alerts (vibration only) | Оповещения о низкой глюкозе (только вибрация) | Channel name, `full` |
| `alert_channel_high_vibrate` | High glucose alerts (vibration only) | Оповещения о высокой глюкозе (только вибрация) | Channel name, `full` |
| `alert_channel_no_data_vibrate` | No glucose data alerts (vibration only) | Оповещения об отсутствии данных глюкозы (только вибрация) | Channel name, `full` |
| `alert_low_title` | Glucose below your low bound | Глюкоза ниже вашей нижней границы | `full`, title |
| `alert_low_persistent_title` | Glucose below your low bound for %1$d min | Глюкоза ниже вашей нижней границы уже %1$d мин | `full`, title of the persistent low alarm |
| `alert_high_title` | Glucose above your high bound | Глюкоза выше вашей верхней границы | `full`, title |
| `alert_value_text` | %1$s at %2$s | %1$s в %2$s | `full`, value with unit, reading time |
| `alert_no_data_title` | No glucose data for %1$d min | Нет данных глюкозы %1$d мин | `full`, title |
| `alert_no_data_text` | Last reading at %1$s | Последнее значение в %1$s | `full` |
| `alert_action_ok` | OK | OK | `full`, acknowledges |
| `background_notification_public` | ddiary · background updates | ddiary · фоновое обновление | Lock-screen version when hidden |
| `background_watch_server` | Watch server | Сервер для часов | Switch |
| `background_watch_port` | Port | Порт | Port field |
| `background_watch_listening` | Listening on %1$d | Работает на порту %1$d | State line |
| `background_watch_busy` | Port %1$d is busy, retrying | Порт %1$d занят, повтор | State line |
| `background_watch_off` | Off | Выключен | State line |
| `background_watch_helper` | For a watch face that reads 127.0.0.1 | Для циферблата, который читает 127.0.0.1 | Helper |
| `background_waiting` | ddiary · waiting for data | ddiary · ожидаем данные | Notification title, empty |
| `background_setup_title` | Keep data current in the background | Обновлять данные в фоне | Setup card |
| `background_setup_action` | Set up | Настроить | Setup card |
| `background_setup_later` | Not now | Не сейчас | Setup card |
| `widget_name` | Glucose | Сахар | Widget picker label |
| `widget_no_data_yet` | No data yet | Пока нет данных | Widget empty |
| `widget_tap_to_open` | Tap to open | Нажмите, чтобы открыть | Widget footer in the stale state |
| `widget_in_range` | in range | в диапазоне | `full`, notification text |
| `widget_below_range` | below range | ниже диапазона | `full` |
| `widget_above_range` | above range | выше диапазона | `full` |
| `widget_forecast_caption` | Forecast · a picture, not advice | Прогноз · картинка, не совет | `full`, footer while the forecast is drawn |
| `widget_forecast_caption_short` | Forecast, not advice | Прогноз, не совет | `full`, the same below 180 dp wide |
| `widget_iob` | IOB %1$s | IOB %1$s | `full`, insulin line |
| `widget_cob` | COB %1$s | COB %1$s | `full`, insulin line |
| `widget_last_bolus` | %1$s U · %2$s | %1$s ед. · %2$s | `full`, insulin line: units, age |
| `watch_forecast_hint` | in 1 h ~%1$s (%2$s–%3$s) | через час ~%1$s (%2$s–%3$s) | `full`, watch hint (spec 8.2) |

The value, age, stale, no-data and trend texts reuse the reading header's keys (UI spec 0006).

## 7. Accessibility

- **Content descriptions:** the widget is one node read with the header's `header_content_description*` keys (value, unit, age, stale, trend from source); `full` adds the range state and "app-computed".
- **Colour:** the range colour is never the only signal: the notification text says the range state, the widget's spoken label says it, and stale has its text.
- **Touch targets:** the whole widget is one tap target; Settings rows are at least 48 dp.

## 8. Edition Boundaries

| Element | Level | Edition | Module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Background updates, Settings rows, setup card | A | `store + full` | `:platform:background`, `:ui-core`, apps | ADR 0009 |
| Watch server switch, port, state | A | `store + full` | `:platform:watch-server`, `:ui-core`, apps | spec 8.2, D218 |
| Notification with value, time, source trend | A | `store + full` | apps through `OngoingNotificationContent` | No interpretation |
| Widget with value, age, source trend, 4-hour line | A | `store + full` | `:platform:widget` | Extension slot for `full` |
| Range band, range colour, range text, app-computed delta | B | `full` | `:app-full`, `:ui-full`, `:insights` | UI spec 0014 rules |
| Widget forecast, insulin line; watch IOB, forecast and hint | F | `full` | `:app-full`, `:ui-full`, `:forecast`, `:model` | T11.36, T11.39; `:platform:widget` and `:platform:watch-server` only show given values |
| Glucose alert notifications (low, high, no data) | B | `full` | `:app-full`, `:insights` | T11.50; `:app-store` cannot see `:insights`, so it has no alert code |
