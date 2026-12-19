# UI Spec 0011: Meter Calibration on the Sensor Screen

- **Status:** Approved (2026-12-19)
- **Epic:** [Later: Glucometer Calibration](../../epics.md#later-glucometer-calibration)
- **Functional spec:** [docs/spec.md 2.4](../../spec.md#24-calibrating-a-new-sensor-with-a-glucometer-level-f-full-only)
- **Module spec:** [docs/specs/0010-calibration.md](../0010-calibration.md), [UI spec 0010](0010-direct-cgm-sensor.md), [UI spec 0001](0001-manual-glucose.md)
- **Edition / Level:** Level F (`full` only); every element here is absent from `:app-store`
- **Mockup:** the calibration card and Settings switch approved by the owner with the epic plan ([D212](../../journal.md))

---

## 1. Purpose and Entry Points

- **Purpose:** show what the user's fingersticks did to the Libre 2 values of the current sensor, let the user exclude a fingerstick from the correction, and turn the correction off. Nothing here suggests when to check or what to do.
- **Entry points:** the "Meter calibration" card on the sensor screen (UI spec 0010), below the sensor card; Settings → Sensor → "Meter calibration" switch. The fingerstick form (UI spec 0001) is unchanged: every saved fingerstick counts by default.

## 2. Fields and Validation

| Field | Input Type / Control | Default | Validation & Constraints | Domain Type / Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Calibration card | Read-only card | "No fingerstick used yet" | "Correction −22 mg/dL now · from fingerstick at 14:05 · fades over the next hours"; second line "Factory value now: 182" | `MeterOffsetLens.offsetAt`, latest factory minute |
| Fingersticks list | List inside the card, this sensor only, newest first | — | Row: time, meter value, factory value at that time, status chip | `calibration_check` (T08.8) |
| Status chip | Chip | — | "Used −22" / "Waiting 15 min" / "Not used: fast change" / "Not used: no sensor data" / "Not used: too far from sensor" / "Excluded" | `CheckVerdict` |
| Use for calibration | Switch per row | On | Off excludes the fingerstick and recomputes the values it changed; on restores it | `CalibrationCoordinator` |
| Meter calibration (Settings → Sensor) | Switch | On | Off: values from the factory scale only, past corrections of this sensor are removed | `CalibrationCoordinator` |

- **Derived values:** the correction shown is the offset at the current minute in the user's unit (mg/dL whole, mmol/L one decimal); values in the list use the same unit.
- **Submission rules:** a switch change applies at once and shows a snackbar "Values updated"; there is no Save.
- **Details settled in T10.43:**
  - The card sits right below the sensor card and is absent without a sensor session; the list shows only the open session's fingersticks, newest first, and is hidden while the setting is off (its chips would read "Used" for values that are not applied).
  - The correction line uses the offset of the lens at the current minute over the used, non-excluded checks, re-read each minute, and the time of the newest such check; "Factory value now" is the newest stored factory minute and is hidden when none exists. With no used check the card shows the "No fingerstick used yet" line (also when fingersticks exist but none is used) and the list.
  - Loading: the progress dot replaces the chip of that row while the exclusion is being stored; the recomputation of the values runs afterwards in the coordinator and is not awaited. A storage failure shows "Could not update values — try again" and the switch stays where the stored state says.
  - A row shows "Excluded" whatever its verdict while its switch is off; a row tap opens the fingerstick in the composer (edit), as a History row does.
  - Settings → Sensor is a new group "Sensor" (`calibration_section`) with the switch; turning off asks first (dialog titled "Meter calibration"), turning on applies at once. The setting is persistent (`SharedPreferences`, on by default).
  - The header label says "calibrated" while the correction at the current minute is at least 1 mg/dL in either direction and "factory" otherwise; it keeps the age like the factory label (`header_source_cgm_direct_calibrated` takes the age).

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no fingerstick in this sensor: "No fingerstick used yet. Fingersticks you log are compared with the sensor."; with the setting off: "Meter calibration is off · values use the factory scale".
- **Loading:** recomputing after a switch: the chip of that row shows a progress dot; the rest stays readable.
- **Error:** "Could not update values — try again" snackbar; the switch returns to its previous position.
- **Success:** the card with the current correction and the list; the header source label reads "Libre 2 · calibrated · 3 min ago" while the correction at the current minute is at least 1 mg/dL, otherwise "Libre 2 · factory · 3 min ago".

## 4. Dialogs and Modals

- **Turn off meter calibration:** "Values of this sensor go back to the factory scale. Fingersticks stay in your diary." Actions **Cancel** / **Turn off**.

## 5. Navigation

- **Inbound:** the sensor screen; Settings → Sensor.
- **Outbound:** a list row opens the fingerstick in History (UI spec 0004).
- **State preservation:** live state only; nothing unsaved.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `calibration_card_title` | Meter calibration | Калибровка по глюкометру | |
| `calibration_none_yet` | No fingerstick used yet. Fingersticks you log are compared with the sensor. | Пока ни одного замера. Замеры глюкометром сравниваются с сенсором. | |
| `calibration_off` | Meter calibration is off · values use the factory scale | Калибровка выключена · значения по заводской шкале | |
| `calibration_now` | Correction %1$s now · from fingerstick at %2$s · fades over the next hours | Поправка %1$s сейчас · по замеру в %2$s · затухает в ближайшие часы | `%1$s` signed value with unit, `%2$s` time |
| `calibration_factory_now` | Factory value now: %1$s | Заводское значение сейчас: %1$s | |
| `calibration_used` | Used %1$s | Учтён %1$s | signed value |
| `calibration_pending` | Waiting 15 min | Ждём 15 мин | |
| `calibration_fast_change` | Not used: fast change | Не учтён: быстрое изменение | |
| `calibration_no_sensor_data` | Not used: no sensor data | Не учтён: нет данных сенсора | |
| `calibration_too_far` | Not used: too far from sensor | Не учтён: слишком далеко от сенсора | |
| `calibration_excluded` | Excluded | Исключён | |
| `calibration_use_switch` | Use for calibration | Учитывать в калибровке | |
| `calibration_setting` | Meter calibration | Калибровка по глюкометру | Settings → Sensor |
| `calibration_values_updated` | Values updated | Значения обновлены | snackbar |
| `calibration_update_failed` | Could not update values — try again | Не удалось обновить значения — попробуйте ещё раз | |
| `calibration_off_dialog_text` | Values of this sensor go back to the factory scale. Fingersticks stay in your diary. | Значения этого сенсора вернутся к заводской шкале. Замеры останутся в дневнике. | |
| `calibration_off_confirm` | Turn off | Выключить | |
| `header_source_cgm_direct_calibrated` | Libre 2 · calibrated · %1$s ago | Libre 2 · откалибровано · %1$s назад | header source label; `%1$s` = age |
| `calibration_section` | Sensor | Сенсор | Settings group heading |
| `calibration_row_values` | %1$s · Meter %2$s · Sensor %3$s | %1$s · Глюкометр %2$s · Сенсор %3$s | time, meter, factory value |
| `calibration_row_values_no_sensor` | %1$s · Meter %2$s | %1$s · Глюкометр %2$s | no factory value paired |
| `calibration_spoken_row` | Fingerstick %1$s, meter %2$s, sensor %3$s, %4$s | Замер %1$s, глюкометр %2$s, сенсор %3$s, %4$s | spoken row; `%4$s` is a `calibration_spoken_*` status |
| `calibration_spoken_row_no_sensor` | Fingerstick %1$s, meter %2$s, %3$s | Замер %1$s, глюкометр %2$s, %3$s | |
| `calibration_spoken_used` | used, correction %1$s | учтён, поправка %1$s | `%1$s` "minus 22" / "plus 5" |
| `calibration_spoken_pending` / `_fast_change` / `_no_sensor_data` / `_too_far` / `_excluded` | waiting 15 minutes / not used, fast change / not used, no sensor data / not used, too far from sensor / excluded | ждём 15 минут / не учтён, быстрое изменение / не учтён, нет данных сенсора / не учтён, слишком далеко от сенсора / исключён | spoken statuses |

## 7. Accessibility

- Each list row reads as one sentence: "Fingerstick 14:05, meter 124, sensor 146, used, correction minus 22".
- Chips carry text, never colour alone; switches have 48 dp targets and their row label.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Calibration card and list | F | `full` only | `:ui-full` | states what was applied; no advice |
| Settings → Sensor switch | F | `full` only | `:ui-full`, placed by `:app-full` | extra Settings slot |
| Header label "calibrated" | F | `full` only | `:app-full` (text in `:ui-full`) | through the Level A header's source-label slot |
| Fingerstick form | A | both | `:ui-core` | unchanged |
