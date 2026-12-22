# UI Spec 0014: Level B Basics in `full` (Target Range, Range Colours, Trend, TIR Tile)

- **Status:** Approved (2026-12-15)
- **Epic:** [EP03](../../epics.md#ep03--real-data--chart)
- **Functional spec:** [docs/spec.md 2.3](../../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [5.1](../../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [6.9](../../spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only)
- **Module spec:** [docs/specs/0007-insights.md](../0007-insights.md), [docs/specs/0006-ui-core.md](../0006-ui-core.md)
- **Edition / Level:** Level B (`full` only); every element here is absent from `:app-store`
- **Prototype:** [UI prototype v8](prototype/README.md), edition `full`: the range band and coloured line on the chart, the Low/High badge, trend arrow and delta in the header, the "TIR 24 h" tile, and the "Target range" row under "full only" in Settings; the Level A screens are [UI spec 0006](0006-glucose-chart.md) and [UI spec 0013](0013-home-and-app-shell.md)

---

## 1. Purpose and Entry Points

- **Purpose:** in the owner's daily `full` build, show at a glance whether glucose is inside the user's own target range, which way it is moving when the source sends no trend, and the share of the last 24 hours in range. Descriptive only: no forecast, no advice, no dose.
- **Entry points:** Home (header, chart, tiles) and Settings → "full only" → Target range. `:app-full` passes the `:ui-full` content into the Level A slots of UI specs 0006 and 0013.

## 2. Fields and Validation

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Target range row | Settings row "Target range" with "70–180 mg/dL" in the display unit; tap opens the target range dialog | 70–180 mg/dL | Section "full only", after the Level A sections (UI spec 0005) | `ObserveTargetRangeUseCase` |
| Target range dialog | Two number fields "Low" and "High" in the display unit, with the unit as suffix | Current range | Both within 30–500 mg/dL (1.7–27.8 mmol/L), Low below High; inline errors; Save disabled until valid; "Reset to 70–180" text button | `UpdateTargetRangeUseCase`, `TargetRange` |
| Range band | Shaded band between the bounds behind the line, bound labels at the right edge | — | Background slot of the chart (UI spec 0006); drawn under gridlines' labels | `TargetRange` |
| Range colours | Line and dots coloured per value: below = `low` colour, in range = `glucose` colour, above = `high` colour; below and above drawn 30% thicker; the minimap line uses the same colours ([D158](../../journal.md)) | — | Line-style slot; colour is never the only cue (the badge and band carry it too) | `RangeStatus` |
| Low/High badge | Badge after the header value: "▼ Low" or "▲ High" on the low/high container colours | Hidden in range | Only for a fresh reading (fresh = at most 15 minutes old, any source; a fingerstick counts too (owner, 2026-12-17); not stale or no data); `LO`/`HI` readings show it too | `RangeStatus` |
| App-computed trend | Arrow about the height of the value's capitals and the signed delta without unit ("+0.2") after the value; "app-computed trend" is a line in the header's info popup, and the spoken label keeps "app-computed" ([D159](../../journal.md)) | — | Only when the source sends no trend and the latest reading is at most 6 minutes old; no app trend while the header shows a fingerstick; hidden when the module returns none; a source trend (Level A) wins | `ObserveGlucoseTrendUseCase` |
| TIR tile | Tile "TIR 24 h" with "88%" and the range "70–180" in the meta line, then the time below range "below 2%" ([D319](../../journal.md)); when coverage is below 70% the below line is hidden with the range (owner, 2026-12-21, [T10.62](../../tasks/C10/T10.62-home-iob-cob-tiles.md)) | — | "—" when no data; when coverage is below 70% the meta line reads "data 45%" instead (consensus coverage minimum, `research`, see spec 0007) | `ObserveTimeInRangeUseCase` |

- **Derived values:** unit conversion only; every number comes from `:insights`.
**Dextrose row** (Level F, `full` only, T10.85, [D447](../../journal.md)) — a slim row on Home in the place and style of the basal reminder row, below it when both show. It logs what the user has already eaten; it never says to eat, how much to eat or that the amount is enough.

| Element | Control | Rules | Mapping |
| :--- | :--- | :--- | :--- |
| Row | "Dextrose · 4 g per tablet", or only "Dextrose" above a count, and the button "Add" | Shows while the newest reading is at most 20 minutes old and either below 70 mg/dL (`LO` counts), or falling with the drawn forecast reaching 70 within 30 minutes. Without a forecast only the first case applies. While it has a count it stays until 10 minutes after the last tap, even when glucose has risen | newest standard-visible reading, `ForecastResult.points` |
| Add | Text button, 48 dp | One tap logs one tablet at the current time; more taps within 10 minutes of the last one raise the count of the same meal record. Fast taps are never lost or doubled | `MealEntryService.log` / `edit` |
| Count and Undo | "3 tablets · 12 g · 15:52" and "Undo" | Undo takes back the last tablet; at the first one it deletes the record | — |
| Tablet weight | Dialog on the first tap, and the row "Dextrose tablet" in Settings, "Food and AI" | Grams of dextrose per tablet, 0.5–20, one decimal; no default and no proposed value; nothing is logged until it is saved | Level B/F settings store |

- **The record** is an ordinary editable meal "Dextrose" with one component: the tablet as unit, all carbohydrate, all of it sugars. A record the user has edited or deleted since the last tap is not touched: the next tap starts a new one.
- **Forecast words:** the row carries no forecast value and no word such as "low soon"; the forecast misses about half of the lows, so a missing row means nothing, and the info text of the forecast says so.
- **Alerts:** the record pauses the low alert like any other meal with carbohydrate logged during a low ([spec 0007](../0007-insights.md), rescue-carb pause); the persistent low alarm is not paused.

- **Submission rules:** the dialog saves only valid values; the new range applies at once to the band, colours, badge, and TIR.

## 3. States (Empty, Loading, Error, Success)

- **Empty:** no readings in 24 hours: the TIR tile shows "—"; no fresh reading: no badge and no trend; the band still shows.
- **Loading:** the tile and trend show nothing until the first value (no spinner), as Home does (UI spec 0013).
- **Error:** a failed range save keeps the dialog open with "Couldn't save the range." and the typed values.
- **Success:** the dialog closes and everything recolours immediately.

## 4. Dialogs and Modals

| Dialog | When | Content | Actions |
| :--- | :--- | :--- | :--- |
| Target range | Tap on the Target range row | Title "Target range"; fields Low and High; helper "Used for the chart colours and time in range. Your own choice, not a recommendation." | "Cancel" closes without saving; "Save" saves; "Reset to 70–180" fills the defaults (not saved until Save) |

## 5. Navigation

- **Inbound:** Settings → Target range; Home slots.
- **Outbound:** the dialog returns to Settings.
- **State preservation:** typed dialog values survive rotation; nothing is saved by leaving.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:insights` | `TargetRange`, `LevelBSettingsStore` port, `ObserveTargetRangeUseCase`, `UpdateTargetRangeUseCase`, `ObserveTimeInRangeUseCase`, `ObserveGlucoseTrendUseCase`, `RangeStatus` (T07.5, T07.2) |
| `:ui-full` | `RangeBandLayer`, `RangeLineStyle`, `RangeBadge`, `AppTrend`, `TimeInRangeTile`, `TargetRangeRow` + `TargetRangeDialog`, `LevelBHomeSlots` (T10.32) |
| `:app-full` | the `LevelBSettingsStore` implementation chosen in spec 0007 and the slot wiring |
| tests | `:insights` JVM tests; Compose UI tests in `:ui-full` for the badge, trend, tile states, and the dialog's validation |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `full_settings_section` | Full edition | Полная версия | Settings section heading |
| `full_target_range` | Target range | Целевой диапазон | Row and dialog title |
| `full_target_range_value` | %1$s–%2$s %3$s | %1$s–%2$s %3$s | Bounds and unit |
| `full_target_low` | Low | Нижняя граница | Field |
| `full_target_high` | High | Верхняя граница | Field |
| `full_target_helper` | Used for the chart colours and time in range. Your own choice, not a recommendation. | Используется для цветов графика и времени в диапазоне. Это ваш выбор, а не рекомендация. | Dialog helper |
| `full_target_error_bounds` | Enter a value from %1$s to %2$s | Введите значение от %1$s до %2$s | Inline error |
| `full_target_error_order` | Low must be below High | Нижняя граница должна быть меньше верхней | Inline error |
| `full_target_reset` | Reset to %1$s | Сбросить на %1$s | `%1$s` = default range |
| `full_target_save_error` | Couldn't save the range. | Не удалось сохранить диапазон. | Banner |
| `full_badge_low` | ▼ Low | ▼ Низко | Header badge |
| `full_badge_high` | ▲ High | ▲ Высоко | Header badge |
| `full_badge_low_description` | low | низко | Header badge accessibility label |
| `full_badge_high_description` | high | высоко | Header badge accessibility label |
| `full_trend_separator` | ` · ` | ` · ` | Joins the app-computed trend meta |
| `full_trend_app` | app-computed trend | тренд рассчитан приложением | Info popup line |
| `full_trend_app_spoken` | app-computed | рассчитано приложением | Spoken app-computed marker in the trend accessibility label |
| `full_dextrose_row` | Dextrose · %1$s g per tablet | Декстроза · %1$s г в таблетке | Row |
| `full_dextrose_title` | Dextrose | Декстроза | Row before the weight is set; meal name |
| `full_dextrose_add` | Add | Добавить | Button |
| `full_dextrose_undo` | Undo | Отменить | Button |
| `full_dextrose_count` | %1$d tablets · %2$s g · %3$s | %1$d таблетки · %2$s г · %3$s | Plurals; count, grams, time |
| `full_dextrose_weight_title` | Dextrose tablet | Таблетка декстрозы | Dialog and Settings row |
| `full_dextrose_weight_field` | Grams of dextrose in one tablet | Граммов декстрозы в одной таблетке | Field; see the pack |
| `full_dextrose_weight_error` | Enter 0.5 to 20 g | Введите от 0,5 до 20 г | Inline |
| `full_forecast_info_misses` | The forecast misses about half of the lows. | Прогноз не видит заранее примерно половину низких. | Forecast info text |
| `full_tir_title` | TIR 24 h | TIR 24 ч | Tile title |
| `full_tir_value` | %1$d%% | %1$d%% | Tile value |
| `full_tir_no_data` | — | — | Tile value when no data |
| `full_tir_coverage` | data %1$d%% | данные %1$d%% | Tile meta when coverage is low |
| `full_tir_below` | below %1$d%% | ниже %1$d%% | Time below range line: share of the 24 h readings below the target range's low limit, the same readings as TIR ([D319](../../journal.md)) |
| `full_tir_content_description` | Time in range, last 24 hours, %1$d percent, range %2$s | Время в диапазоне за 24 часа, %1$d процентов, диапазон %2$s | Tile accessibility label; `%2$s` = spoken range, e.g. "70 to 180 mg/dL" |
| `full_tir_range_description` | %1$s to %2$s %3$s | от %1$s до %2$s %3$s | Spoken target range for the TIR tile; bounds and unit |
| `full_trend_flat`, `full_trend_rising`, `full_trend_falling`, `full_trend_rising_fast`, `full_trend_falling_fast`, `full_trend_rising_very_fast`, `full_trend_falling_very_fast` | steady, rising, falling, rising fast, falling fast, rising very fast, falling very fast | стабильно, растёт, падает, быстро растёт, быстро падает, очень быстро растёт, очень быстро падает | TalkBack for the arrow |
| `full_trend_content_description` | %1$s, %2$s, %3$s | %1$s, %2$s, %3$s | Trend arrow word, delta, and app-computed marker accessibility label |
| `full_trend_delta_description` | %1$s in 5 minutes | %1$s за 5 минут | Spoken delta in the trend label; `%1$s` = spoken signed delta |
| `full_trend_plus` | plus %1$s | плюс %1$s | Spoken positive delta |
| `full_trend_minus` | minus %1$s | минус %1$s | Spoken negative delta |

*(Level B copy lives in `:ui-full` resources, [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md) amendment, D121.)*

## 7. Accessibility

- **Content descriptions:** the header reads "Glucose 124 mg/dL, high, rising, plus 4 in 5 minutes, app-computed"; the tile reads "Time in range, last 24 hours, 88 percent, range 70 to 180 mg/dL"; the band is not focusable.
- **Touch targets:** the row, dialog fields, and buttons at least 48 dp.
- **Dynamic text:** the badge wraps under the value at large font scales; the tile keeps the percentage on one line.
- **Semantics:** range status is text (badge) as well as colour; dialog errors are announced (live region).

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Target range row and dialog | B | `full` only | `:ui-full` | User's choice, never a recommendation |
| Range band and range colours | B | `full` only | `:ui-full` through the chart slots | Descriptive |
| Low/High badge | B | `full` only | `:ui-full` through the header slot | Fresh readings only |
| App-computed trend and delta | B | `full` only | `:ui-full` through the header slot | No extrapolation; source trend wins |
| Dextrose row and tablet weight | F | `full` only | `:ui-full` through a Home slot | Logs only; no advice |
| TIR 24 h tile | B | `full` only | `:ui-full` through the extra-tiles slot | Coverage shown when low |
