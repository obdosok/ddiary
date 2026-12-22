# UI Spec 0018: Activity Band on the Chart and the Manual Activity Record

- **Status:** Approved (2026-12-20, [D354](../../journal.md); reported to the owner after the fact under [D389](../../journal.md))
- **Epic:** [Later: Activity](../../epics.md#later-activity)
- **Functional spec:** [docs/spec.md 2.3](../../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [3.5](../../spec.md#35-physical-activity-level-a), [3.6](../../spec.md#36-composer--level-a)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md)
- **Edition / Level:** Level A (`store` + `full`)
- **Research:** [research 0013](../../research/0013-physical-activity-metric-and-insulin-sensitivity.md)

---

## 1. Purpose and Entry Points

- **Purpose:** see heart rate, steps and exercise sessions on the same timeline as glucose, and record a session by hand. The band shows recorded data only: it never labels an effect on glucose, never shows zones, and never suggests anything.
- **Entry points:** the activity band is part of the Home chart card and the fullscreen chart ([UI spec 0006](0006-glucose-chart.md)); the manual record is the **Activity** tab of the composer (＋, [UI spec 0013](0013-home-and-app-shell.md)), which joins the tabs as **Meal · Insulin · Glucose · Activity**; editing a session opens the same form from History or a span's marker menu.

## 2. Fields and Validation

**Activity band** (`ChartActivityBand`, its own file in `:ui-core` chart; T10.17)

| Element | Rule |
| :--- | :--- |
| Band | A strip of 40 dp under the glucose plot and above the time axis, sharing its viewport, zoom and pan; shown only when the loaded range has any activity data, otherwise absent (no empty strip) |
| Height budget (Home card) | The Home card's chart canvas keeps its 160 dp minimum for the glucose plot and grows by the band's 40 dp when the band is present, so the plot keeps at least 124 dp (at font scale 1); the card never shrinks the plot to make room. Y-axis labels keep at least 26 dp between them: a label that would overlap the previous one is dropped. Both rules also hold on the fullscreen chart (D358) |
| Open possibility | If the Home card with the band and real data reads badly on the owner's phone, the band moves to the fullscreen chart like sleep, rather than more tuning; the phone check decides (D359) |
| Heart rate line | One point per minute (bpm averaged over the minute), fixed scale 40–180 bpm (values outside are clamped to the edge), a gap where two points are more than 5 minutes apart; colour `dataActivity` |
| Steps fallback | When the visible window holds no heart rate, the band draws steps per minute instead, fixed scale 0–160, as a line with the same gap rule; never both lines at once |
| Steps strip (T10.81, [D443](../../journal.md)) | With the heart rate line, a strip along the bottom of the band, inside its 40 dp, shows the mean steps per minute over 5 minutes (the minutes that have a sample) in `dataActivity`: below 10 nothing, 10–39 is 2 dp at 35 % alpha, 40–79 is 4 dp at 65 %, 80 and more is 6 dp at full alpha. The heart rate line and the type names stay above the strip's 8 dp. The levels are display choices, never named as zones. No strip when the window has no heart rate (the steps line shows) or no steps |
| Tap outside a session (T10.81) | A tap on the band where no session is shows a short message with the time and what is known there: heart rate, steps per minute, or both; nothing when neither is known. A tap on a session opens its menu, as below |
| Scale label | One small label at the band's top-left: "180 bpm" or "160 steps/min", so the scale is always readable |
| Sessions | Each session is a span behind the band from start to end, `dataActivity` at low alpha, with its type glyph at the start; manual and imported sessions look the same, the source is in the marker menu |
| Marker menu | Tapping a span opens the chart marker menu ([UI spec 0006](0006-glucose-chart.md)) with type, time range, duration, intensity if set, the source, and Edit / Delete for a manual session (Delete only hides an imported one, spec 4.3); a tap that hits a glucose or record marker goes to that marker, and the span's touch area (48 dp tall, at least 48 dp wide) starts at the band's top edge; Edit and Delete appear only when the host provides them (T10.75) |
| History row (T10.78) | A `TimelineRow` per active session in the History feed, placed by its start among the other records: title the type, subtitle the duration, the intensity if set and, for an imported session, its source name, trailing the time range (`history_row_activity_range`); the accessibility text is the merged title, subtitle and range with the action "Edit". A tap on a manual session opens the composer Activity form in edit mode; a tap on an imported one opens a read-only details dialog (the marker menu's lines) with "Show on chart" and Delete, which hides it through the delete confirmation. "Show on chart" (also a chip of the edit form of a manual session) opens Home with the chart focused on the session start (T04.76). Search ignores sessions |

**Sleep strip** (`ChartSleepStrip`, its own file in `:ui-core` chart; T10.76; UI prototype update first)

| Element | Rule |
| :--- | :--- |
| Where | Fullscreen chart only; the Home card shows the activity band but never the sleep strip, so the glucose plot keeps its height (D358) |
| Strip | A strip of 24 dp directly under the activity band (or under the glucose plot when there is no band), sharing the viewport, zoom and pan; shown only when the loaded range has a sleep session, otherwise absent |
| Session | A bar from start to end in `dataSleep`; a session without stages is one flat bar |
| Stages | When the source gives stages, four levels from top to bottom: awake, REM, light, deep; generic "sleeping" and "out of bed" are drawn on the light and awake levels; a legend of the four names appears as the accessibility text, not as drawn labels |
| Marker menu | Tapping a bar opens the chart marker menu with start–end, total duration, minutes per stage when present, and the source (`chart_activity_menu_source`); no score, no zone words, no effect text. The touch area starts at the strip's top edge, is 48 dp tall and at least 48 dp wide, and a tap that hits a glucose or record marker goes to that marker; where the activity span's 48 dp area and a sleep bar overlap, the multi-marker menu lists both |
| Unknown stage | A stage the source marks unknown has no row and is not drawn; its minutes are not listed |
| Colour | `dataSleep` ([design system 2.2](design-system.md#22-data-colours-level-a-ui-core)) |

**Activity tab** (`ActivityForm`, T10.75)

| Field | Input Type / Control | Default | Validation & Constraints | Domain Type / Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Type | Chip row: Walking, Running, Cycling, Swimming, Strength, Interval training, Other | Walking | Required | `ActivityType` |
| Start | `TimeChip` ([UI spec 0013](0013-home-and-app-shell.md)) | Now minus the duration ("finished now") | Never in the future | `EventTime` through the injected converter |
| Duration | Chips 15 · 30 · 45 · 60 · 90 · 120 min plus a minutes field | 30 min | 1–720 min; start + duration never in the future | `ActivitySession` end time |
| Intensity | Chip row: Light, Moderate, Vigorous; tapping the selected chip clears it | Not set | Optional | `ActivityIntensity?` |
| Note | Single-line text field | Empty | Optional, at most 200 characters, stored verbatim | `ActivitySession.note` |

- **Derived values:** the end time shown under Duration ("until 14:30"), computed from start and duration.
- **Submission rules:** Save is enabled when type, start and duration are valid; saving writes one session through `ActivityEntryService` with provenance `manual`. No glucose, trend or insulin values are read or shown by the form.

**Health Connect row** (Settings → Data sources, below the local companion row; `store` and `full`; T11.61)

| State | Shows | Action |
| :--- | :--- | :--- |
| Not installed | "Health Connect is not installed" | **Install** opens the Health Connect page of the store |
| Needs an update | "Update Health Connect to read activity" | **Update** opens the same page |
| Access needed | "Allow heart rate, steps, exercise and sleep" | **Allow** opens the system permission screen for the four read permissions (heart rate, steps, exercise, sleep); after a refusal the row offers **Open settings**. When only sleep is missing, activity keeps syncing and the row also offers **Refresh** |
| Connected | "Last sync 5 min ago" (the age updates every minute; "Never synced" before the first sync) | **Refresh** syncs now and shows progress in the row |
| Failed | "Couldn't read Health Connect. Try again." under the last-sync line | **Refresh** |

- The row reads activity and sleep only (T11.62: **Refresh** and the foreground sync run both sources, each with its own sync cursor and status); the row's last-sync line is the activity source's. A missing sleep permission never blocks the activity sync. It never writes to Health Connect. It asks for no history or background permission: the first sync reads the last 30 days.
- A change in the system permission or in the installed app is picked up when the app returns to the foreground.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no activity data in the loaded range → no band. A new form has Walking, 30 min, start "finished now", intensity not set, an empty note.
- **Loading:** the band appears with the chart's own loading; the form's Save shows progress and locks the footer.
- **Error:** inline duration and time errors under their fields (text plus error colour, announced); storage failure shows "Couldn't save. Your entry is still here." above the footer and keeps every value. `ActivityEntryService` logs write failures as `diary.activity_write_failed`, never with times, type or note.
- **Success:** the sheet closes with the composer's Save undo ([UI spec 0013](0013-home-and-app-shell.md)); the span appears on the chart through the change stream.

## 4. Dialogs and Modals

- Discard changes, date and time pickers: as [UI spec 0013](0013-home-and-app-shell.md).
- Delete a session (T10.77): from the editor's Delete action or the chart marker menu, the record editor's delete confirmation ([UI spec 0004](0004-history-and-edit.md)) names the type and duration, then the snackbar "Record deleted" offers Undo, which restores the session. A manual session is deleted; an imported one is only hidden here and does not return on re-import ([spec 4.3](../../spec.md)), and its confirmation adds `delete_message_activity_imported`. The dialog is hosted once by the app shell, so it shows over the sheet and over the chart.

## 5. Navigation

- **Inbound:** composer tab `activity`; editor route with a session id.
- **Outbound:** Save or Cancel close the sheet; a span's "Show on chart" keeps the chart at the span's time.
- **State preservation:** form values survive rotation and process death like the other composer tabs.

## 6. String Keys for Localization

| String Key | English (`en`) | Russian (`ru`) | Notes / Placeholders |
| :--- | :--- | :--- | :--- |
| `composer_tab_activity` | Activity | Активность | Tab label |
| `activity_type_walking` | Walking | Ходьба | |
| `activity_type_running` | Running | Бег | |
| `activity_type_cycling` | Cycling | Велосипед | |
| `activity_type_swimming` | Swimming | Плавание | |
| `activity_type_strength` | Strength | Силовая | |
| `activity_type_interval` | Interval training | Интервальная | |
| `activity_type_other` | Other | Другое | |
| `activity_duration_label` | Duration | Длительность | |
| `activity_duration_minutes` | %1$d min | %1$d мин | `%1$d` minutes |
| `activity_until` | until %1$s | до %1$s | `%1$s` end time |
| `activity_intensity_label` | Intensity | Интенсивность | |
| `activity_intensity_light` | Light | Лёгкая | |
| `activity_intensity_moderate` | Moderate | Средняя | |
| `activity_intensity_vigorous` | Vigorous | Высокая | |
| `activity_note_label` | Note | Заметка | |
| `activity_error_duration` | Enter 1 to 720 minutes | Введите от 1 до 720 минут | |
| `activity_error_future` | The activity can't end in the future | Активность не может закончиться в будущем | |
| `source_health_connect_title` | Health Connect | Health Connect | Row title |
| `source_health_connect_not_installed` | Health Connect is not installed | Health Connect не установлен | |
| `source_health_connect_update` | Update Health Connect to read activity | Обновите Health Connect, чтобы читать активность | |
| `source_health_connect_needs_access` | Allow heart rate, steps, exercise and sleep | Разрешите пульс, шаги, тренировки и сон | |
| `source_health_connect_connected` | Last sync %1$s | Последняя синхронизация %1$s | `%1$s` age, e.g. "5 min ago" |
| `source_health_connect_never_synced` | Never synced | Ещё не синхронизировано | |
| `source_health_connect_failed` | Couldn't read Health Connect. Try again. | Не удалось прочитать Health Connect. Повторите. | |
| `source_health_connect_install` | Install | Установить | Button |
| `source_health_connect_update_action` | Update | Обновить | Button |
| `source_health_connect_allow` | Allow | Разрешить | Button |
| `source_health_connect_open_settings` | Open settings | Открыть настройки | Button |
| `chart_sleep_stage_awake` | Awake | Бодрствование | Stage name (marker menu, accessibility) |
| `chart_sleep_stage_rem` | REM | REM | |
| `chart_sleep_stage_light` | Light | Лёгкий | |
| `chart_sleep_stage_deep` | Deep | Глубокий | |
| `chart_sleep_duration` | Slept %1$s | Сон %1$s | `%1$s` duration, e.g. "7 h 20 min" (built from `age_hours_minutes`, `age_hours` or `activity_duration_minutes`) |
| `chart_marker_menu_sleep` | %1$s · %2$s | %1$s · %2$s | Line in the multi-marker menu: `%1$s` "Slept …", `%2$s` time range (`chart_activity_range`) |
| `chart_sleep_description` | %1$s, %2$s | %1$s, %2$s | Bar content description: "Slept …", time range |
| `chart_sleep_stage_line` | %1$s: %2$s | %1$s: %2$s | Marker menu line per stage with minutes: stage name, duration; only when the source gives stages |
| `chart_sleep_legend` | Sleep stages from top to bottom: %1$s, %2$s, %3$s, %4$s | Стадии сна сверху вниз: %1$s, %2$s, %3$s, %4$s | Accessibility text of the chart when a visible or loaded session has stages: awake, REM, light, deep |
| `chart_activity_scale_bpm` | 180 bpm | 180 уд/мин | Band scale label |
| `chart_activity_scale_steps` | 160 steps/min | 160 шаг/мин | Band scale label |
| `chart_activity_session_description` | %1$s, %2$s to %3$s | %1$s, с %2$s до %3$s | Span content description: type, start, end |
| `chart_activity_source_manual` | Manual | Вручную | Source line of the marker menu for a manual session; an imported session shows its source name (`source_health_connect_title`) |
| `chart_marker_menu_activity` | %1$s · %2$s | %1$s · %2$s | Line in the multi-marker menu: `%1$s` type, `%2$s` time range |
| `history_row_activity_range` | %1$s–%2$s | %1$s–%2$s | History row trailing time range: start, end |
| `chart_activity_range` | %1$s to %2$s | с %1$s до %2$s | Time range of a session |
| `chart_activity_menu_intensity` | Intensity: %1$s | Интенсивность: %1$s | Marker menu line, shown only when the intensity is set |
| `chart_activity_menu_source` | Source: %1$s | Источник: %1$s | Marker menu line |
| `chart_activity_band_heart_rate` | Heart rate, %1$d to %2$d bpm | Пульс, от %1$d до %2$d уд/мин | Band content description: lowest and highest value of the visible window |
| `chart_activity_band_steps` | Steps, %1$d to %2$d per minute | Шаги, от %1$d до %2$d в минуту | Same, for the steps fallback |
| `chart_activity_band_steps_strip` | Steps, up to %1$d per minute | Шаги, до %1$d в минуту | Added to the heart rate description when the steps strip shows (T10.81) |
| `chart_activity_point_heart_rate` | %1$s · %2$d bpm | %1$s · пульс %2$d | Tap outside a session: time, heart rate |
| `chart_activity_point_steps` | %1$s · %2$d steps/min | %1$s · %2$d шаг/мин | Same, steps only |
| `chart_activity_point_both` | %1$s · %2$d bpm · %3$d steps/min | %1$s · пульс %2$d · %3$d шаг/мин | Same, both |
| `chart_activity_band_empty` | No heart rate or steps in this window | Нет пульса и шагов в этом окне | Band content description when the visible window holds neither |
| `delete_record_activity` | %1$s, %2$s | %1$s, %2$s | Delete confirmation record text: type, duration (`activity_duration_minutes`) |
| `delete_message_activity_imported` | It came from another app. Delete only hides it here and it won't come back on the next sync. | Она пришла из другого приложения. Удаление только скрывает её здесь, и она не вернётся при следующей синхронизации. | Added to the delete confirmation for an imported session |

## 7. Accessibility

- **Content descriptions:** the band reads "Heart rate, 62 to 141 bpm" (or steps) for the visible window; each span reads its type and time range; type glyphs are never the only cue.
- **Touch targets:** spans and chips at least 48 dp tall in their touch area.
- **Dynamic text & layout:** chips wrap at `fontScale >= 1.5`; the band height stays fixed and its label may be hidden when it does not fit.
- **Contrast & semantics:** `dataActivity` is validated against both surfaces when it is added to the design system (T10.17); the line is never the only cue for a session.

## 8. Edition and Level of Every Element

| UI Element / Slot | Level | Edition | Owner Module | Notes / Safety Constraint |
| :--- | :---: | :---: | :--- | :--- |
| Activity band, sessions, marker menu | A | `store + full` | `:ui-core` | Data only: no zones, no effect labels |
| Activity tab form | A | `store + full` | `:ui-core` | No glucose, insulin or dose content of any kind |
| Sleep strip and marker menu | A | `store + full` | `:ui-core` | Data only: no sleep score, no effect text |
| Health Connect row | A | `store + full` | `:ui-core` (state), apps (permission screen) | Reads activity and sleep only, never writes; no history or background permission |
