# UI Spec 0006: Glucose Chart, Reading Header, and Data Sources

- **Status:** Approved (2026-12-15)
- **Epic:** [EP03](../../epics.md#ep03--real-data--chart)
- **Functional spec:** [docs/spec.md 2.2](../../spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [2.3](../../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [4.3](../../spec.md#43-actions-on-records-level-a-unexplained-rise-edits-are-level-f-full-only) (Show on chart, deleted imported records)
- **Module spec:** [docs/specs/0006-ui-core.md](../0006-ui-core.md), [docs/specs/0004-diary.md](../0004-diary.md), [local-events-api-v1.md](../local-events-api-v1.md)
- **Edition / Level:** Level A (`store` + `full`); the range band, range colours, Low/High badge, app-computed trend, and TIR tile are Level B (`full` only, UI spec 0014, T10.31); forecast and What-if are Level F (later)
- **Prototype:** [UI prototype v11](prototype/README.md) — the Home chart card and fullscreen chart (`index.html#home`, phase EP03), the reading header with the "CGM data" demo switch, and Settings → Data sources (`index.html#settings`); the Home layout and bottom bar are [UI spec 0013](0013-home-and-app-shell.md), the record editor is [UI spec 0004](0004-history-and-edit.md)

---

## 1. Purpose and Entry Points

- **Purpose:** see the glucose curve with the insulin, meals, and fingersticks that explain it; see how fresh the latest reading is; and keep the imported data current. The chart describes what was recorded; it never interprets, recommends, or predicts in Level A.
- **Entry points:** Home (the chart card replaces the three latest records from EP02a, UI spec 0013); the fullscreen button on the card; "Show on chart" in the record editor (with the record's time); the Refresh and Sources buttons of the header card; Settings → Data sources.

## 2. Fields and Validation

**Reading header** (`GlucoseHeader`, top of Home)

| State | Shows | Rule |
| :--- | :--- | :--- |
| Fresh | A card centred on the value: the value in `valueHero` without a unit label, then any trend arrow; under them one small line with the delta ("−3 in 5 min") when there is a trend, then the age only while the reading is late ("6 min ago", from 5 minutes); an info button (ⓘ, 48 dp target) in the card's top-right corner; the info popup shows the unit ("mg/dL"), "Companion · 3 min ago" and any trend origin | The unit stays in the spoken header, the popup and Settings; the number format already differs (mg/dL whole, mmol/L one decimal) ([D159](../../journal.md)). Under 5 minutes the age is only in the popup and the spoken header, so a 1-minute source does not show "0 min" all the time; from 5 minutes it is on the card, so an old value never reads as current ([D164](../../journal.md)). The latest standard-visible reading of any source (a newer fingerstick wins and reads "fingerstick · 3 min ago"); age updates every minute. Only the local companion is "Companion" and only manual readings are "fingerstick"; another source shows the age only. A manual fingerstick always keeps this look at any age |
| Source trend | Arrow about the height of the value's capitals after the value; the signed delta without unit on the line under it; "trend from source" in the info popup | Only when the source sends delta or trend (spec 2.3); the companion sends none, so the Level A header shows none; never computed in Level A |
| Stale | Value in the muted style; the line under the value reads "stale · 22 min" in the warning style; card "Last value 22 min ago · waiting for a new value" with **Refresh** and **Sources** | The latest non-manual reading is older than 15 minutes |
| No data | "—" instead of the value; card "No CGM data for 3 h · the companion is not responding" with **Refresh** and **Sources** | The latest non-manual reading is older than 1 hour; the second line names the last sync result (not responding, or no new readings) and is omitted while the result is unknown; a passive display, not the Level B alert |
| No reading ever | "—" and "No readings yet" | As in EP02a |

**Chart card** (Home) and **fullscreen chart**

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Toolbar and span | Home: icon buttons Now, Jump to date, Fullscreen at the end of the card's top row, no span chips; fullscreen adds the chips 3 h · 6 h · 24 h · 3 d | 6 h, ending now | On Home pinch changes the span and Now returns to 6 h ending now; in fullscreen a chip sets the span and returns the window to now ([D158](../../journal.md), [D164](../../journal.md)) | `ChartViewport` |
| Reading line | Line through the readings; dots when the span is 6 h or less | — | Standard-visible readings only (`IMPLAUSIBLE` and deleted hidden); one line only: where several automatic sources overlap, the readings of the highest-priority source are shown and another source's readings fill only its gaps of more than 15 minutes (the app sets the priority; `full` puts direct Libre 2 first, [D233](../../journal.md)); the line connects only readings of the same source channel and breaks where two of them are more than 15 minutes apart ([D142](../../journal.md)); fingersticks are markers, not line points | `ObserveChartWindowUseCase` (T10.2) |
| `LO` / `HI` | A "LO" or "HI" label at the bottom or top edge at the reading's time | — | Shown as distinct markers, never as a number (spec 2.2) | `GlucosePlausibilityStatus` |
| Y axis | Gridlines with labels in the display unit: 50 … 250 mg/dL, or 3 … 12 mmol/L | 40–250 mg/dL | Extends upwards in 50 mg/dL steps (up to 500) when a visible value is higher; never rescales below 40 | `DisplayUnit` |
| X axis | A faint vertical line with a centred time label every 30 min (span ≤ 2 h), 1 h (≤ 8 h), 2 h (≤ 14 h) or 6 h (≤ 30 h); dates at midnight above that; the midnight line is stronger than the others. A label that would cross the plot edge or touch its neighbour is left out, its line stays (T10.82) | — | Local time of each reading's own UTC offset | `EventTime` |
| Readout | Touch and hold, then drag: a vertical line and "13:20 · 124 mg/dL · 4 U bolus" | Hidden | Snaps to the nearest reading; lists the events within 15 minutes | — |
| Pan and zoom | One-finger drag pans; pinch zooms; a double tap away from markers halves the span around the tapped time (T10.82) | — | Span between 1 h and 3 d; panning stops at now (now plus the forecast headroom while a forecast exists) and at the oldest loaded day | T10.29, T10.70 |
| Minimap | Strip under the chart with the 3 loaded days: the glucose line, small meal and insulin marks, a clearly visible line at each midnight without a date label, and the visible window as a frame | Last 3 days | Tap moves the window there; dragging the frame pans the main chart with it, stopping at the live end (now plus any forecast headroom) and the oldest loaded day; after a jump to an older date it shows that day ±1 day ([D158](../../journal.md)) | T10.29, T10.34 |
| Now | Icon button | — | Returns the window to the default: 6 h ending now, or, while a forecast exists, 3 h before now to the end of the forecast headroom, and follows new readings again ([D164](../../journal.md), [D343](../../journal.md)) | — |
| Jump to date | Icon button opening a date picker | Today | Days after today are disabled; picking a day shows that whole day (24 h); data older than 3 days loads through `:diary` | T10.29 |
| Fullscreen | Icon button | — | Opens the chart alone: system bars hidden, landscape allowed, the span chips and the same readout; back returns to Home with the same window | T10.29 |
| Day label | The date of the visible window in the free space above the plot, "Sat 20 December", or both dates when midnight is inside the window | Hidden at the live end | Shown while the window is away from the live end; it changes as the window moves, takes no extra height and follows the record time zone of the X axis (T10.82) | — |
| Event markers | Bolus: filled triangle in the top lane; basal: outlined triangle; meal: circle in the bottom lane; fingerstick: diamond at its value | — | Dose and carbs labels when the span is 24 h or less, each with an outline in the card colour so the glucose line never runs through the text (an imported meal without carbs has no label, never "0 g"); air shots are not drawn (they stay in History); an `OUT_OF_RANGE` fingerstick has the neutral mark | T10.30 |

- **Following now:** while the window ends at the live end, new readings move it; after a pan, zoom or jump it stays where the user left it until Now (or a chip in fullscreen).
- **Forecast headroom** (`full` only, UI spec 0016, [D343](../../journal.md)): while the screen's forecast slot has a positive `extendMs` (4 h, the engine's horizon), the chart's time axis simply continues that long past now: the live end is now + headroom, the live window ends there (7 h by default: 3 h of readings and the whole 4 h forecast), the loaded range and the pan limit end there, Now and a chip return there, and following keeps tracking it as time passes. Zoom works inside the same range. Nothing recorded is drawn right of now. Without a forecast (`store`, chip off, no forecast or insufficient data: `extendMs` 0) the live end is now and the chart behaves as above.
- **Marker taps:** every marker has a 48 dp hit area; a tap opens the record editor (UI spec 0004) for insulin, fingersticks and meals; an imported meal opens its read-only view as in History (T10.82); when several markers share the tapped spot, a small menu lists them.
- **Level B/F slots** (filled only by `:app-full`, T10.32): a line style per value (Level A: one neutral colour; it colours the minimap line too), a background layer (range band), a header trailing slot (badge, app-computed trend), and the extra-tiles slot of UI spec 0013; the `headerMeta` slot adds lines to the header's info popup ([D159](../../journal.md)).
- **Derived values:** unit conversion only (`GlucoseValue`, `DisplayUnit`); no statistics in Level A.

**Data sources** (Settings section, UI spec 0005 row "Data sources")

| Row | Status line | Action | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Local companion | "Connected · synced 13:20, 2 min ago" / "Not responding · last sync 3 h ago" / "Not synced yet · open the companion app" / "New installation found · needs your confirmation" | **Refresh** (with progress while a sync runs) or **Review** for a new installation | Refresh starts a sync, or joins the one already running | `ObserveSyncStatusUseCase`, `SyncSourceUseCase` (T04.20) |
| Nightscout, xDrip+, Health Connect | "Later" | — | Not clickable | — |

- **Sync triggers in EP03:** when the app comes to the foreground and on Refresh ([D136](../../journal.md)); continuous background updates come later (T11.29). An automatic sync shows nothing unless it finds a new installation; a Refresh shows its result in a snackbar.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no readings in the visible window: "No glucose readings in this period" in the chart area, markers still drawn; no glucose data at all yet: "Glucose readings appear here once a data source is connected." with a **Data sources** button.
- **Loading:** local data appears without a spinner on Home (UI spec 0013); a jump to an older date shows a thin progress bar on the chart until that day is loaded; Refresh shows its progress in the Data sources row and on the Refresh button.
- **Error:** a failed load of an older day: "Couldn't load this day." with Retry in the chart area; a failed Refresh: snackbar "The companion is not responding. Open the companion app and try again." or "Couldn't sync. Try again."; the chart keeps what it shows. A failed sync never removes or changes stored records.
- **Success:** the chart, header, and History update reactively after a sync, an edit, a delete, or an Undo; Refresh shows "Synced: %d new records" or "Up to date".

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| New companion installation | A sync finds that the companion's installation changed (`source_id`, [ADR 0005](../../adr/0005-local-companion-loopback-ingestion.md)); shown once per app start over any screen, and again from **Review** | Title "New companion installation"; text "The companion app was reinstalled or its data was reset. Import records from the new installation? Records already in the diary stay." | "Not now" (focused first) closes it and leaves the row in "needs your confirmation"; "Import" confirms, pins the new installation, and syncs |
| Date picker | Jump to date | Material date picker | Days after today disabled; Cancel keeps the window |
| Marker menu | A tap hits several markers | One line per record ("Bolus 4 U · 13:20") | A line opens that record as a single tap would |
| Record editor, delete and Undo | Marker tap | UI spec 0004 (the delete text for an imported record says it will not come back, [D135](../../journal.md)) | — |

## 5. Navigation

- **Inbound:** Home with an optional focus time (Show on chart: the window centres on that time, loading its day when it is older than 3 days, and stops following now); the fullscreen chart with the current window; Settings → Data sources.
- **Outbound:** a marker opens the record editor and returns to the chart; Sources opens Settings → Data sources; back from fullscreen returns to Home.
- **State preservation:** the span, window, and fullscreen survive rotation and bottom-bar switches; leaving Home by back resets the window to now on the next visit; the new-installation dialog survives rotation.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:diary` | `ObserveChartWindowUseCase` (readings and events of the loaded days), `ObserveLatestReadingUseCase` (header), `SyncSourceUseCase`, `ObserveSyncStatusUseCase`, `ConfirmNewSourceInstallationUseCase` (T04.20) |
| `:ui-core` | `ChartViewport` + `ChartLoadedRange` (pure span, window, loaded-range math), `ChartGeometry` (time and value to pixels, unit ticks, gaps), `GlucoseChartCanvas` (drawing only), `ChartMarkers` (marker layout and hit areas), `ChartReadout`, `ChartRangeBar` (chips and icon buttons), `ChartDatePicker`, `ChartMinimap`, `ChartNavigationController` + `ChartDayLoader` (jump, focus time, older-day loading and retry), `FullscreenChartScreen`, `ChartViewModel` + `ChartUiState`, `GlucoseHeader` states, `DataSourcesSection`, `NewSourceInstallationDialog` |
| `:app-store`, `:app-full` | the foreground sync trigger, the fullscreen route, Show on chart, and the slots (`:app-full` fills the Level B ones in T10.32) |
| tests | viewport and geometry JVM tests; state-holder tests for windows, header states, and sync status; Compose UI tests for chips, minimap tap, marker taps, header cards, the Data sources row, and the dialog |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `header_source_companion` | Companion · %1$s ago | Компаньон · %1$s назад | `%1$s` = age |
| `header_trend_from_source` | trend from source | тренд от источника | Only when the source sends it |
| `header_stale` | stale | устарело | Corner age prefix |
| `header_stale_age` | stale · %1$s | устарело · %1$s | Age line when stale; `%1$s` = age |
| `header_delta` | %1$s in 5 min | %1$s за 5 мин | Line under the value; `%1$s` = signed delta without unit |
| `header_late_age` | %1$s ago | %1$s назад | Age on the line under the value from 5 minutes; `%1$s` = age |
| `header_info` | Source and trend | Источник и тренд | Info button content description |
| `header_stale_card` | Last value %1$s ago | Последнее значение %1$s назад | `%1$s` = age |
| `header_stale_waiting` | waiting for a new value | ожидаем новое значение | Second line |
| `header_no_data_card` | No CGM data for %1$s | Нет данных CGM %1$s | `%1$s` = age |
| `header_companion_not_responding` | the companion is not responding | компаньон не отвечает | Second line |
| `header_no_new_readings` | no new readings | новых значений нет | Second line |
| `header_content_description` | Glucose %1$s %2$s, %3$s, %4$s | Глюкоза %1$s %2$s, %3$s, %4$s | Spoken header; value, unit, source, age |
| `header_content_description_stale` | Glucose %1$s %2$s, %3$s, %4$s, stale | Глюкоза %1$s %2$s, %3$s, %4$s, устарело | Spoken header; adds stale |
| `header_content_description_trend` | Glucose %1$s %2$s, %3$s, %4$s, trend from source | Глюкоза %1$s %2$s, %3$s, %4$s, тренд от источника | Spoken header; adds source trend |
| `header_content_description_stale_trend` | Glucose %1$s %2$s, %3$s, %4$s, stale, trend from source | Глюкоза %1$s %2$s, %3$s, %4$s, устарело, тренд от источника | Spoken header; adds stale and source trend |
| `header_content_description_no_source` | Glucose %1$s %2$s, %3$s | Глюкоза %1$s %2$s, %3$s | Spoken header for sources with no label; value, unit, age |
| `header_content_description_no_source_stale` | Glucose %1$s %2$s, %3$s, stale | Глюкоза %1$s %2$s, %3$s, устарело | Spoken header with no source label; adds stale |
| `header_content_description_no_source_trend` | Glucose %1$s %2$s, %3$s, trend from source | Глюкоза %1$s %2$s, %3$s, тренд от источника | Spoken header with no source label; adds source trend |
| `header_content_description_no_source_stale_trend` | Glucose %1$s %2$s, %3$s, stale, trend from source | Глюкоза %1$s %2$s, %3$s, устарело, тренд от источника | Spoken header with no source label; adds stale and source trend |
| `common_refresh` | Refresh | Обновить | Button |
| `header_sources` | Sources | Источники | Button |
| `chart_range_3h`, `chart_range_6h`, `chart_range_24h`, `chart_range_3d` | 3 h, 6 h, 24 h, 3 d | 3 ч, 6 ч, 24 ч, 3 д | Chips |
| `chart_now` | Back to now | К текущему времени | Icon button label |
| `chart_jump_to_date` | Go to date | Перейти к дате | Icon button label |
| `chart_fullscreen` | Full screen | На весь экран | Icon button label |
| `chart_minimap` | Overview of 3 days. Tap or drag the frame to move there. | Обзор 3 дней. Нажмите или потяните рамку, чтобы перейти. | Minimap label |
| `chart_action_earlier`, `chart_action_later` | Earlier, Later | Раньше, Позже | TalkBack custom actions on the chart |
| `chart_lo`, `chart_hi` | LO, HI | LO, HI | Markers; not translated |
| `chart_empty_window` | No glucose readings in this period | За этот период нет измерений глюкозы | Chart area |
| `chart_empty_no_source` | Glucose readings appear here once a data source is connected. | Измерения глюкозы появятся здесь после подключения источника данных. | With the Data sources button |
| `chart_day_load_error` | Couldn't load this day. | Не удалось загрузить этот день. | With Retry |
| `chart_summary` | Glucose chart, %1$s: latest %2$s, lowest %3$s, highest %4$s %5$s. %6$s | График глюкозы, %1$s: последнее %2$s, минимум %3$s, максимум %4$s %5$s. %6$s | `%1$s` span, `%2$s`–`%4$s` values, `%5$s` unit, `%6$s` event counts |
| `chart_summary_events` | Boluses: %1$d, basal doses: %2$d, meals: %3$d, fingersticks: %4$d. | Болюсов: %1$d, базала: %2$d, приёмов пищи: %3$d, измерений глюкометром: %4$d. | Event counts |
| `chart_day_range` | %1$s – %2$s | %1$s – %2$s | Day label when midnight is inside the window; both dates |
| `chart_readout` | %1$s · %2$s | %1$s · %2$s | `%1$s` time, `%2$s` value; also joins each event line of the readout |
| `chart_marker_bolus` | %1$s bolus | %1$s болюс | Bolus readout line |
| `chart_marker_basal` | %1$s basal | %1$s базал | Basal readout line |
| `chart_marker_carbs` | %1$s g | %1$s г | Meal marker label and readout carbs |
| `chart_marker_meal` | %1$s · %2$s | %1$s · %2$s | Meal readout line: text and carbs |
| `chart_marker_meal_no_carbs` | Carbs not set | Углеводы не указаны | Meal readout |
| `chart_marker_edit` | Edit | Изменить | Marker node action label |
| `chart_marker_units` (plural) | %1$s unit / %1$s units | %1$s единица / %1$s единицы / %1$s единиц | Spoken insulin dose unit in marker descriptions |
| `chart_marker_bolus_description` | Bolus %1$s, %2$s | Болюс %1$s, %2$s | Spoken marker; units, time |
| `chart_marker_basal_description` | Basal %1$s, %2$s | Базал %1$s, %2$s | Spoken marker; units, time |
| `chart_marker_meal_description` | Meal %1$s, %2$s | Приём пищи %1$s, %2$s | Spoken marker; meal line, time |
| `chart_marker_fingerstick_description` | Fingerstick %1$s, %2$s | Глюкометр %1$s, %2$s | Spoken marker; value, time |
| `chart_marker_lo_description` | low, below sensor range | низкое, ниже диапазона датчика | Spoken LO marker |
| `chart_marker_hi_description` | high, above sensor range | высокое, выше диапазона датчика | Spoken HI marker |
| `chart_marker_menu_bolus` | Bolus %1$s · %2$s | Болюс %1$s · %2$s | Marker menu line; dose with unit, time |
| `chart_marker_menu_basal` | Basal %1$s · %2$s | Базал %1$s · %2$s | Marker menu line; dose with unit, time |
| `chart_marker_menu_meal` | %1$s · %2$s | %1$s · %2$s | Marker menu line; meal line, time |
| `chart_marker_menu_fingerstick` | Fingerstick %1$s · %2$s | Глюкометр %1$s · %2$s | Marker menu line; value, time |
| `sources_title` | Data sources | Источники данных | Section heading |
| `sources_companion` | Local companion | Локальный компаньон | Row |
| `sources_status_connected` | Connected · synced %1$s, %2$s ago | Подключён · синхронизация %1$s, %2$s назад | `%1$s` time, `%2$s` age |
| `sources_status_not_responding` | Not responding · last sync %1$s ago | Не отвечает · последняя синхронизация %1$s назад | |
| `sources_status_never` | Not synced yet · open the companion app | Ещё не синхронизирован · откройте приложение-компаньон | |
| `sources_status_new_installation` | New installation found · needs your confirmation | Найдена новая установка · нужно подтверждение | |
| `sources_review` | Review | Проверить | Button |
| `sources_later` | Nightscout, xDrip+, Health Connect | Nightscout, xDrip+, Health Connect | Row title |
| `sources_later_status` | Later | Позже | Row status |
| `sync_done` | Synced: %d new records | Синхронизировано: новых записей — %d | Plural |
| `sync_up_to_date` | Up to date | Новых данных нет | Snackbar |
| `sync_not_responding` | The companion is not responding. Open the companion app and try again. | Компаньон не отвечает. Откройте приложение-компаньон и попробуйте снова. | Snackbar |
| `sync_failed` | Couldn't sync. Try again. | Не удалось синхронизировать. Попробуйте снова. | Snackbar |
| `new_source_title` | New companion installation | Новая установка компаньона | Dialog |
| `new_source_message` | The companion app was reinstalled or its data was reset. Import records from the new installation? Records already in the diary stay. | Приложение-компаньон переустановлено или его данные сброшены. Загрузить записи из новой установки? Уже загруженные записи останутся в дневнике. | Dialog |
| `new_source_not_now` | Not now | Не сейчас | Dialog |
| `new_source_import` | Import | Загрузить | Dialog |
| `editor_show_on_chart`, `common_retry`, `history_source_companion` | (existing) | (existing) | UI specs 0004, 0013 |

## 7. Accessibility

- **Content descriptions:** the chart is one node read as `chart_summary` for the visible window, with custom actions "Earlier" and "Later" that move the window by one span; each marker is its own focusable node after the chart ("Bolus 4 units, 13:20"); insulin, fingerstick and meal markers have the action "Edit", and LO and HI markers have no action; the minimap and icon buttons have their labels; LO and HI markers read "low, below sensor range" and "high, above sensor range".
- **Touch targets:** markers, chips, icon buttons, Refresh, and dialog buttons at least 48 dp.
- **Dynamic text:** at large font scales the fullscreen chips wrap to two lines; on Home the chart keeps at least 160 dp of height; Home may scroll (D117); axis labels keep their size and thin out instead of overlapping.
- **Semantics:** the reading header is one merged node whose description uses the `header_content_description*` keys and includes "stale" in the stale state; the stale and no-data cards and the sync snackbars are announced (live region); stale is "stale" text plus the muted style, never colour alone; the new-installation dialog focuses "Not now" first.

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Reading header with source, age, stale and no-data states | A | `store + full` | `:ui-core` | Passive age display (spec 2.3) |
| Source-provided delta and trend | A | `store + full` | `:ui-core` | Only when the source sends them |
| Chart line, LO/HI, axes, chips, readout, pan, zoom, minimap, jump to date, fullscreen | A | `store + full` | `:ui-core` | `IMPLAUSIBLE` hidden |
| Event markers and marker taps | A | `store + full` | `:ui-core` | Air shots not drawn |
| Data sources section, Refresh, new-installation dialog | A | `store + full` | `:ui-core` | Loopback companion only (ADR 0005) |
| Range band, range colours, Low/High badge, app-computed trend and delta, TIR tile | B | `full` only | `:ui-full` through the slots | UI spec 0014 (T10.31) |
| Forecast band, What-if, unexplained-rise markers | F | `full` only | `:ui-full` | Later epics |
