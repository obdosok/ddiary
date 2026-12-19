# UI Spec 0009: NFC Smart-Pen Scan Flow and NFC Pens Settings

- **Status:** Approved (2026-12-19, [D200](../../journal.md))
- **Epic:** [Later: NFC Smart Pen](../../epics.md#later-nfc-smart-pen)
- **Functional spec:** [docs/spec.md 3.1.2](../../spec.md#312-reading-smart-insulin-pens-via-nfc-level-a-mandatory-feature), [3.1.3](../../spec.md#313-air-shot--priming-handling-level-a--data-hygiene), [5.2](../../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md) (section 2), [docs/specs/0005-ingestion-and-platform.md](../0005-ingestion-and-platform.md) (section 5)
- **Edition / Level:** Level A (`store` + `full`)
- **Prototype:** [UI prototype v12](prototype/README.md) — the "NFC pen: hold" and "error" buttons in the bar, the pen sheet, and Settings (`index.html#settings`)

---

## 1. Purpose and Entry Points

- **Purpose:** log what a smart pen has dispensed by holding it to the phone, mark likely air shots, and manage the pens read so far. A dose log only: nothing here suggests, calculates or rates a dose.
- **Entry points:** holding a NovoPen 6 / Echo Plus to the phone while ddiary is on any screen (the app shell's NFC reader-mode switch, [ADR 0010](../../adr/0010-nfc-smart-pen-reading.md)); Settings → Data sources → NFC pens. There is no scan button and no tap-to-launch.

## 2. Fields and Validation

**Pen sheet** — a modal bottom sheet over the current screen with one of five states:

| State | Content | Actions |
| :--- | :--- | :--- |
| Reading | Progress indicator, "Reading the pen…", hint "Hold the pen to the back of the phone until the result appears" | none (the sheet cannot be dismissed while reading) |
| New pen | "New pen", subtitle "<model> · No. …<last 4 of serial> · <n> doses in memory"; "Which insulin is in this pen?" with the visible catalog insulins as chips grouped Bolus and Basal (default: the bolus insulin `ResolveDefaultInsulinUseCase` returns); "Import doses" chips "last 7 days" (default) · "all in memory" | Cancel (nothing saved, pen not remembered) · Save (enabled when an insulin is chosen) |
| Result | Title "<insulin> pen read"; subtitle "New doses: <n> · already in the diary: <m> · site: <default site or Not set>"; one row per new dose (local time, units with one decimal shown only when not whole, "new" or "air shot · not counted in calculations") with an air-shot switch; rows "already in the diary (<source>)" for skipped doses of the last 24 hours; footnote "Change time, site or delete in History" | Undo import (only when n > 0) · Done |
| Nothing new | Result with "No new doses" and no switches | Done |
| Error | Title and text by failure: tag lost ("The pen was moved away too early — hold it again until the result appears; doses already read are not duplicated"), not a pen ("This NFC tag is not a supported pen"), unsupported ("This pen model or firmware is not supported yet"), malformed or storage failure ("Could not read the pen — try again") | Got it |

- **Validation:** none typed by the user; dose units, times and air-shot flags come from the pen and the rule in [spec 3.1.3](../../spec.md#313-air-shot--priming-handling-level-a--data-hygiene); the switch writes through `ToggleAirShotUseCase`.
- **Submission rules:** doses are saved when the read completes (no review step, [D200](../../journal.md)); New pen → Save remembers the pen (`PenRegistry.remember`) and runs the import with the chosen window; Undo import deletes the listed new doses like History's delete; a second tap while a sheet is open replaces it with Reading.

**Settings → Data sources → NFC pens** (Level A):

| Row | Control | Rules |
| :--- | :--- | :--- |
| One row per pen | "<insulin>", subtitle "<model> · No. …<last 4> · read <relative time>"; tap opens an action sheet: Change insulin (catalog chips as in New pen) · Forget pen | Forget asks "Forget this pen? Doses already saved stay; the next read asks for the insulin again." |
| Empty | "No pens yet — hold a pen to the phone while ddiary is open" | — |
| NFC off or missing | "NFC is off — turn it on in the phone settings" with a button opening the system NFC settings; "This phone has no NFC" without a button | from `NfcAdapter` state |

**Settings → Insulins** gains: "Air-shot window" — segmented 1 · 2 · 3 · 5 min (default 2), caption "A dose of up to 2 U followed by a larger one from the same pen within this time is marked as an air shot" (`SetAirShotWindowUseCase`). The existing "Default injection site" row's caption names NFC pen reads.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** NFC pens list empty state (section 2).
- **Loading:** the Reading state; no other screen locks.
- **Error:** the Error state; nothing is written on a failed read; the next tap starts a fresh read.
- **Success:** Result or Nothing new; History, Home and the chart update through the existing change streams; a basal pen's dose closes the basal reminder.

## 4. Dialogs and Modals

- Pen sheet (above): dismissed by Done, Cancel, Got it, back, or a tap on the scrim, except while Reading.
- Forget pen confirmation (Cancel · Forget).
- Change insulin chooser (bottom sheet with catalog chips; Save).

## 5. Navigation

- **Inbound:** a tag routed by the app shell's reader-mode switch to the pen flow's state holder; Settings → Data sources → NFC pens.
- **Outbound:** Done and Undo stay on the current screen; the NFC off row opens the system NFC settings.
- **State preservation:** a read in progress is lost on rotation or process death (the user taps again; nothing was written); the open Result sheet survives rotation.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `nfc_pen_reading` | Reading the pen… | Читаю ручку… | |
| `nfc_pen_reading_hint` | Hold the pen to the back of the phone until the result appears | Держите ручку у задней панели телефона, пока не появится результат | |
| `nfc_pen_new_title` | New pen | Новая ручка | |
| `nfc_pen_new_subtitle` | %1$s · No. …%2$s · %3$d doses in memory | %1$s · № …%2$s · в памяти доз: %3$d | model, last 4 of serial, count |
| `nfc_pen_which_insulin` | Which insulin is in this pen? | Какой инсулин в этой ручке? | |
| `nfc_pen_import_window` | Import doses | Импортировать дозы | |
| `nfc_pen_window_7_days` | last 7 days | последних 7 дней | |
| `nfc_pen_window_all` | all in memory | все в памяти | |
| `nfc_pen_result_title` | %1$s pen read | Ручка %1$s прочитана | insulin name |
| `nfc_pen_result_subtitle` | New doses: %1$d · already in the diary: %2$d · site: %3$s | Новых доз: %1$d · уже в дневнике: %2$d · место: %3$s | |
| `nfc_pen_no_new` | No new doses | Новых доз нет | |
| `nfc_pen_dose_new` | new | новая | |
| `nfc_pen_dose_air_shot` | air shot · not counted in calculations | подготовка (в воздух) · не учитывается в расчётах | |
| `nfc_pen_dose_already` | already in the diary (%1$s) | уже есть (%1$s) | source label |
| `nfc_pen_source_manual` | entered manually | вручную | source label for a manual dose |
| `nfc_pen_source_other` | another source | другой источник | source label without its own name |
| `nfc_pen_air_shot_switch` | Air shot | Подготовка (в воздух) | switch label |
| `nfc_pen_edit_in_history` | Change time, site or delete in History | Время, место и удаление — в Истории | |
| `nfc_pen_undo_import` | Undo import | Отменить импорт | |
| `nfc_pen_done` | Done | Готово | |
| `nfc_pen_error_lost_title` | The pen was moved away too early | Ручку убрали слишком рано | |
| `nfc_pen_error_lost_text` | Hold it again until the result appears. Doses already read are not duplicated. | Приложите ручку ещё раз и держите до результата. Уже прочитанные дозы не продублируются. | |
| `nfc_pen_error_not_pen` | This NFC tag is not a supported pen | Эта NFC-метка — не поддерживаемая ручка | |
| `nfc_pen_error_unsupported` | This pen model or firmware is not supported yet | Эта модель или прошивка ручки пока не поддерживается | |
| `nfc_pen_error_generic` | Could not read the pen — try again | Не удалось прочитать ручку — попробуйте ещё раз | |
| `nfc_pen_got_it` | Got it | Понятно | |
| `settings_nfc_pens` | NFC pens | NFC-ручки | |
| `settings_nfc_pen_row_subtitle` | %1$s · No. …%2$s · read %3$s | %1$s · № …%2$s · чтение %3$s | relative time |
| `settings_nfc_pens_empty` | No pens yet — hold a pen to the phone while ddiary is open | Ручек пока нет — приложите ручку к телефону при открытом ddiary | |
| `settings_nfc_off` | NFC is off — turn it on in the phone settings | NFC выключен — включите его в настройках телефона | |
| `settings_nfc_missing` | This phone has no NFC | В этом телефоне нет NFC | |
| `settings_nfc_pen_change_insulin` | Change insulin | Изменить инсулин | |
| `settings_nfc_pen_forget` | Forget pen | Забыть ручку | |
| `settings_nfc_pen_forget_confirm` | Forget this pen? Doses already saved stay; the next read asks for the insulin again. | Забыть ручку? Сохранённые дозы останутся; при следующем чтении снова спросим инсулин. | |
| `settings_air_shot_window` | Air-shot window | Окно подготовки (в воздух) | |
| `settings_air_shot_window_caption` | A dose of up to 2 U followed by a larger one from the same pen within this time is marked as an air shot | Доза до 2 ЕД, за которой той же ручкой в это время идёт большая, помечается как подготовка | |

## 7. Accessibility

- **Content descriptions:** the progress indicator announces "Reading the pen"; each air-shot switch is labelled with the dose and time ("Air shot, 2 U at 13:58").
- **Touch targets:** chips, switches and buttons at least 48 dp.
- **Dynamic text & layout:** the sheet scrolls at `fontScale >= 1.5`; the footer buttons stay visible.
- **Contrast & semantics:** the sheet's title is a heading; the result and error titles are announced as a live region; air shots are marked by text, not colour alone.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Pen sheet (all states) | A | `store` + `full` | `:ui-core` | dose log only; no dose suggestion, total or rating |
| "not counted in calculations" wording | A | `store` + `full` | `:ui-core` | describes the flag; calculations exist only in `full` |
| Settings → NFC pens, air-shot window | A | `store` + `full` | `:ui-core` | |
| NFC reader-mode switch and routing | A | `store` + `full` | `:app-store`, `:app-full` | `full` also routes Libre tags to `:cgm-direct` (Level F) |
