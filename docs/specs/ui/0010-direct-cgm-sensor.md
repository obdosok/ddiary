# UI Spec 0010: Direct CGM Sensor Setup and Status (Libre 2)

- **Status:** Approved (2026-12-19)
- **Epic:** [Later: Direct CGM (Libre 2)](../../epics.md#later-direct-cgm-libre-2)
- **Functional spec:** [docs/spec.md 2.1](../../spec.md#21-glucose-data-sources-mixed-levels-a-f), [9.3](../../spec.md#93-level-f--full-only)
- **Module spec:** [docs/specs/0008-cgm-direct.md](../0008-cgm-direct.md), [docs/specs/0009-data-f.md](../0009-data-f.md), [ADR 0011](../../adr/0011-direct-libre2-reading-with-oop2.md)
- **Edition / Level:** Level F (`full` only); every element here is absent from `:app-store`
- **Mockup:** the owner approved the four-panel mockup (Data sources row, takeover dialog, active sensor, warm-up / lost link / ended) with the epic plan ([D202](../../journal.md)); the prototype gets these panels when T10.42 is built

---

## 1. Purpose and Entry Points

- **Purpose:** connect the phone directly to the user's Libre 2 sensor, show the sensor's state and stream, rescan to fill history, and release the sensor.
- **Entry points:** Settings → Data sources → row "Libre 2 direct" (`full` only, after the Level A rows of UI spec 0006); an `NfcV` tag read while no sensor is confirmed opens this screen with the scan result; the header info popup's "Sensor" link.

## 2. Fields and Validation

| Field | Input Type / Control | Default | Validation & Constraints | Domain Type / Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Data sources row | Status row | "Not set up" | Status line: "Not set up" / "Streaming · %s ago" / "Warm-up · %s left" / "No packets for %s" / "Sensor ended" | `LinkState`, `SensorLifecycle` |
| OOP2 line | Read-only line | — | "OOP2 installed · signature pinned" / "OOP2 not installed" / "OOP2 signature changed" with **Review** | OOP2 package check (ADR 0011 Section 4) |
| Sensor card | Read-only card | — | Title "Libre 2 · %serial"; status pill; "Running %d %h · ends in %d %h"; "Last NFC scan %time · +%n history points"; "Scale: factory" | `SensorScanned`, `sensor_session` |
| Scan again | Button | — | Always enabled; shows "Hold the phone to the sensor" until a tag is read or 30 s pass | `Libre2Reader` |
| Release sensor | Button | — | Opens the release dialog | stops `Libre2Stream`, ends the session |
| New sensor | Button (ended or failed state) | — | Shows the scan hint; a new serial starts a new session | `SensorLifecycle` |

- **Derived values:** age and time left from the sensor age and family lifetime (14 or 15 days); no glucose value is shown on this screen except on the meter calibration card ([UI spec 0011](0011-meter-calibration.md)).
- **Details settled in T10.42:**
  - A scan reads the tag first; only when its serial is not yet confirmed does the takeover dialog open, and streaming is enabled by the one call the **Take over and scan** action makes. **Cancel** enables nothing.
  - "Hold the phone to the sensor" ends after 30 s with no error; "Reading the sensor…" starts when a tag is read.
  - **Scan again** with "OOP2 not installed" shows that error (with "What is OOP2?") instead of scanning; with "OOP2 signature changed" it opens the signature dialog.
  - A failed or expired sensor shows the neutral "Sensor ended" pill with **New sensor**; **New sensor** only shows the scan hint, as **Scan again** does.
  - Every finished scan shows the "+%n history points" snackbar, also for 0.
  - Durations: under 1 h "42 min", under 1 day "2 h 5 min", else "3 d 4 h"; the status values are minutes as of the last live emission, so the state source re-emits each minute.
  - The row sits right after the Level A "Data sources" rows, before the NFC pen rows. The status pill carries its words visibly; no extra content description.
- **Details settled in T11.23:**
  - The screen is a shell overlay (back returns to the previous screen), reachable from the Data sources row and from a tag read with no confirmed sensor; the header info popup's "Sensor" link comes with T10.43 through `:ui-core`'s `LocalHeaderSourceLink` slot (empty by default), filled by `:app-full` for `cgm_direct` readings; it closes the popup and opens this screen.
  - **What is OOP2?** opens a small dialog with a static text (`cgm_direct_oop2_help_text` in `:app-full`).
  - A pin storage failure shows "OOP2 not installed", which also stops scanning; the Data sources and card status come from the stored session, the last reading and the stream's last packet (a status older than 5 minutes is "No packets for %s").
- **Submission rules:** streaming is enabled only after the takeover dialog is confirmed for that serial; a rescan of a confirmed serial needs no dialog.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** "Not set up": the OOP2 line and the scan hint "Start the sensor in LibreLink first, then hold the phone to it."
- **Loading:** during an NFC read and the OOP2 round trip a progress line "Reading the sensor…" (at most 12 s per OOP2 request).
- **Error:** "OOP2 not installed" (no scan possible, link to the OOP2 explanation); "OOP2 did not answer — try again"; "This sensor is not supported" (Libre 3, other region, second generation); "Sensor not started — start it in LibreLink"; "Scan failed — hold the phone still and try again"; "Bluetooth permission needed" with **Allow**; each keeps the last good card visible.
- **Success:** the sensor card with pill "Streaming · 1 min ago" (green), "Warm-up · 42 min left" (amber), "No packets for 12 min · reconnecting" (amber, with the hint "Hold the phone to the sensor to fill the history"), "Sensor ended" (neutral, **New sensor**); a rescan shows a snackbar "+%n history points".

## 4. Dialogs and Modals

- **Take over the sensor** (first scan of a serial): "ddiary will be the only app getting this sensor's Bluetooth. The companion and LibreLink stop getting live values and alarms. Values use the factory scale, without meter calibration. To give the sensor back, scan it in the companion." Actions **Cancel** / **Take over and scan**.
- **Release sensor:** "ddiary stops reading this sensor. Scan it in the companion or LibreLink to give it back." Actions **Cancel** / **Release**.
- **OOP2 signature changed:** "The OOP2 app was reinstalled with a different signature. Use it only if you installed it yourself." Actions **Not now** / **Trust new signature**.

## 5. Navigation

- **Inbound:** Settings → Data sources; NFC tag routing from the app shell; the header info popup.
- **Outbound:** back to Data sources; **Allow** opens the system permission request; the OOP2 explanation opens a static help text.
- **State preservation:** the screen reads live state; nothing is unsaved; a scan in progress survives rotation and is dropped on leave.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `cgm_direct_row_title` | Libre 2 direct | Libre 2 напрямую | Data sources row |
| `cgm_direct_not_set_up` | Not set up | Не настроен | |
| `cgm_direct_streaming` | Streaming · %1$s ago | Поток · %1$s назад | `%1$s` = age |
| `cgm_direct_warm_up` | Warm-up · %1$s left | Прогрев · ещё %1$s | |
| `cgm_direct_no_packets` | No packets for %1$s · reconnecting | Нет пакетов %1$s · переподключаюсь | |
| `cgm_direct_ended` | Sensor ended | Сенсор закончился | |
| `cgm_direct_oop2_ok` | OOP2 installed · signature pinned | OOP2 установлен · подпись закреплена | |
| `cgm_direct_oop2_missing` | OOP2 not installed | OOP2 не установлен | |
| `cgm_direct_oop2_changed` | OOP2 signature changed | Подпись OOP2 изменилась | with Review |
| `cgm_direct_card_title` | Libre 2 · %1$s | Libre 2 · %1$s | serial |
| `cgm_direct_running` | Running %1$s · ends in %2$s | Работает %1$s · до конца %2$s | |
| `cgm_direct_last_scan` | Last NFC scan %1$s · +%2$d history points | Последний NFC %1$s · +%2$d точек истории | |
| `cgm_direct_scale_factory` | Scale: factory | Шкала: заводская | |
| `cgm_direct_scan_hint` | Start the sensor in LibreLink first, then hold the phone to it. | Сначала запустите сенсор в LibreLink, затем поднесите к нему телефон. | |
| `cgm_direct_hold_phone` | Hold the phone to the sensor | Поднесите телефон к сенсору | |
| `cgm_direct_reading` | Reading the sensor… | Читаю сенсор… | |
| `cgm_direct_scan_again` | Scan again | Сканировать снова | |
| `cgm_direct_release` | Release sensor | Отпустить сенсор | |
| `cgm_direct_new_sensor` | New sensor | Новый сенсор | |
| `cgm_direct_backfill_done` | +%1$d history points | +%1$d точек истории | snackbar |
| `cgm_direct_fill_hint` | Hold the phone to the sensor to fill the history | Поднесите телефон к сенсору, чтобы дозаполнить историю | |
| `cgm_direct_error_oop2_timeout` | OOP2 did not answer — try again | OOP2 не ответил — попробуйте ещё раз | |
| `cgm_direct_error_unsupported` | This sensor is not supported | Этот сенсор не поддерживается | |
| `cgm_direct_error_not_started` | Sensor not started — start it in LibreLink | Сенсор не запущен — запустите его в LibreLink | |
| `cgm_direct_error_scan` | Scan failed — hold the phone still and try again | Скан не удался — держите телефон неподвижно и повторите | |
| `cgm_direct_permission_needed` | Bluetooth permission needed | Нужно разрешение Bluetooth | with Allow |
| `cgm_direct_allow` | Allow | Разрешить | |
| `cgm_direct_takeover_title` | Take over the sensor? | Забрать сенсор? | |
| `cgm_direct_takeover_message` | ddiary will be the only app getting this sensor's Bluetooth. The companion and LibreLink stop getting live values and alarms. Values use the factory scale, without meter calibration. To give the sensor back, scan it in the companion. | ddiary станет единственным получателем Bluetooth от этого сенсора. Компаньон и LibreLink перестанут получать живые значения и тревоги. Значения — в заводской шкале, без калибровки глюкометром. Чтобы вернуть сенсор, отсканируйте его в компаньоне. | |
| `cgm_direct_takeover_confirm` | Take over and scan | Забрать и сканировать | |
| `cgm_direct_release_message` | ddiary stops reading this sensor. Scan it in the companion or LibreLink to give it back. | ddiary перестанет читать этот сенсор. Отсканируйте его в компаньоне или LibreLink, чтобы вернуть. | |
| `cgm_direct_release_confirm` | Release | Отпустить | |
| `cgm_direct_oop2_changed_message` | The OOP2 app was reinstalled with a different signature. Use it only if you installed it yourself. | OOP2 переустановлен с другой подписью. Используйте его, только если ставили сами. | |
| `cgm_direct_oop2_trust` | Trust new signature | Доверять новой подписи | |
| `cgm_direct_duration_days_hours` | %1$d d %2$d h | %1$d д %2$d ч | durations of a day or more; shorter ones reuse `age_minutes`, `age_hours`, `age_hours_minutes` |
| `cgm_direct_oop2_help` | What is OOP2? | Что такое OOP2? | link under "OOP2 not installed" |
| `header_source_cgm_direct` | Libre 2 · factory · %1$s ago | Libre 2 · заводская · %1$s назад | header source label in `full` |
| `header_source_cgm_direct_link` | Sensor | Сенсор | the header info popup's link to this screen (T10.43) |

*(Level F copy lives in `:app-full` / `:ui-full` resources per [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md); Cancel and Not now reuse the existing keys.)*

## 7. Accessibility

- **Content descriptions:** the status pill reads as text ("Streaming, 1 minute ago"); never colour alone (each pill has its words).
- **Touch targets:** 48 dp for every button and the row.
- **Dynamic text & layout:** the card lines wrap at `fontScale >= 1.5`; buttons stack vertically on narrow screens.
- **Contrast & semantics:** the progress line and errors are a polite `liveRegion`; dialogs focus their title.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Data sources row "Libre 2 direct" | F | `full` only | `:ui-full`, placed by `:app-full` | extra row slot after the Level A rows |
| Sensor screen and dialogs | F | `full` only | `:ui-full` | no glucose value, no advice |
| Header source label for `cgm_direct` | F | `full` only | `:app-full` | through the Level A header's source-label slot (`LocalHeaderSourceLabel`, empty by default); says "factory" until a calibration lens applies ([UI spec 0011](0011-meter-calibration.md)) |
| Header info popup "Sensor" link | F | `full` only | `:app-full`, through `:ui-core`'s `LocalHeaderSourceLink` (empty by default) | opens this screen |
| NFC routing to this screen | F | `full` only | `:app-full` shell | Libre reader first in the shell's reader-mode switch |
