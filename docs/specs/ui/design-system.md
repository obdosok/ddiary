# ddiary Design System

- **Status:** Approved by the owner (2026-12-14); event glyphs are provisional and will be revisited
- **Scope:** visual tokens and core components for every screen in `:ui-core`, `:app-store`, and `:app-full`
- **Inputs:** [navigation map](navigation-map.md), [docs/spec.md](../../spec.md), [`:ui-core` module spec](../0006-ui-core.md), [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md)

Screen specs reference these tokens and components by name and never redefine them. A screen that needs a new token or component adds it here first.

---

## 1. Principles

1. **Dense, not busy.** The home screen is an information panel (current value, stat tiles, chart), not an empty landing page. Density comes from structure (tiles, aligned numbers), not from long text lines.
2. **Numbers first.** Values use tabular figures and a fixed unit position so they can be compared at a glance.
3. **Colour encodes identity or range, never an instruction.** No colour, icon, or word on any screen suggests a dose, a "good" or "bad" choice, or an action to take. `ddiary` is not a medical device.
4. **Never colour alone.** Every colour meaning is also carried by shape, text, or position.
5. **Editions are build-time.** Level B/F tokens and components live only in `full` modules; `store` never contains them, hidden or disabled.
6. **Light and dark are equal.** Both schemes are designed and validated; the app follows the system setting. Dynamic colour (Material You) is not used, so data colours stay predictable.

## 2. Colour

### 2.1 UI scheme (Level A, `:ui-core`)

A fixed Material 3 colour scheme on neutral graphite surfaces. Violet is reserved for app chrome and is never a data colour.

| Role | Light | Dark | Use |
| :--- | :--- | :--- | :--- |
| `background` | `#FBFBFA` | `#14171A` | Screen background |
| `surface` | `#FFFFFF` | `#1B1F23` | Cards, sheets, chart surface |
| `surfaceContainer` | `#F2F2F0` | `#22272C` | Tiles, chips, input fields |
| `onSurface` | `#1B1D1F` | `#E6E8EA` | Primary text and numbers |
| `onSurfaceVariant` | `#5C6166` | `#A3A9AF` | Labels, units, timestamps |
| `outline` / `outlineVariant` | `#C9CCCF` / `#E3E5E6` | `#3A4047` / `#2C3136` | Borders, dividers, chart grid |
| `primary` / `onPrimary` | `#5646C8` / `#FFFFFF` | `#B9AEFF` / `#241A6B` | Primary buttons, selected tab, focus |
| `primaryContainer` / `onPrimaryContainer` | `#E6E1FF` / `#1E1460` | `#3B2FA0` / `#E6E1FF` | Navigation indicator, selected chips |
| `warning` | `#8F5E00` | `#C98E0A` | The "stale · 22 min" line and the overdue basal clock; always with text, never the glucose value or `error` |
| `error` family | Material 3 baseline | Material 3 baseline | Input validation and failure banners only |

Measured contrast (WCAG): `warning` is 4.97:1 on light `surfaceContainer` (5.57:1 on `surface`) and 5.28:1 on dark `surfaceContainer` (5.81:1 on `surface`); text roles are at least 5.5:1 on every surface they sit on; `primary` on `surface` is 6.8:1 (light) and 8.3:1 (dark). `error` never marks a glucose value, a range, or the out-of-range marker ([`:ui-core` spec](../0006-ui-core.md#material-3-theme-tokens)).

### 2.2 Data colours (Level A, `:ui-core`)

| Token | Light | Dark | Mark shape (always paired) |
| :--- | :--- | :--- | :--- |
| `dataGlucose` | `#2B3036` | `#E6E8EA` | Line and small dots; neutral ink |
| `dataFingerstick` | `#2B3036` | `#E6E8EA` | Hollow diamond on the line |
| `dataInsulin` | `#257DE0` | `#338CED` | Bolus: filled down-triangle; basal: hollow down-triangle; label "4 U" |
| `dataMeal` | `#00B894` | `#00A888` | Filled circle; label "45 g" |
| `dataActivity` | `#9059AF` | `#9E70BA` | Activity band: heart rate or steps line, session spans at low alpha with the type glyph at the start; scale label "180 bpm" or "160 steps/min" |
| `dataSleep` | `#362BAD` | `#9DA6D5` | Sleep strip (fullscreen chart only): a flat bar, or stage rows (awake, REM, light, deep from top to bottom) over a faint bar of the session; the stage names are accessibility text |

The glucose line is neutral ink in both editions: in `store` the app does not interpret glucose, so a reading has no range colour.

### 2.3 Range colours (Level B, `full` only)

Owned by `:app-full` (not `:ui-core`); applied to the glucose line, the header value badge, and analytics.

| Token | Light | Dark | Paired encoding |
| :--- | :--- | :--- | :--- |
| `rangeLow` | `#EC4647` | `#E5484D` | Down-chevron glyph and "Low" text on the value; line segment below target |
| `rangeHigh` | `#F2A600` | `#C98E0A` | Up-chevron glyph and "High" text on the value; line segment above target |
| `rangeInTarget` | `dataGlucose` | `dataGlucose` | In target is neutral ink, never green or "good"; in the analytics stacked bar `dataGlucose` at 30% over the card surface, so a full-strength block does not hide the small ends ([D371](../../journal.md)) |
| `targetBand` | `onSurface` at 6% | `onSurface` at 8% | Neutral band between the target bounds, bounds labelled on the axis |

Forecast (Level F, `full` only) uses `dataGlucose` dashed with a `targetBand`-style neutral confidence band; What-if draws only a second dashed band in `primary` at 40%.

### 2.4 Validation record

The data and range hues were validated together, all pairs, with the dataviz palette validator (OKLab ΔE ×100) on 2026-12-14:

- Light (`#257DE0`, `#00B894`, `#EC4647`, `#F2A600` on `#FBFBFA`): pass; worst colour-vision-deficiency pair ΔE 10.2, worst normal-vision pair ΔE 21.8. `dataMeal` and `rangeHigh` are below 3:1 against the light surface, so they always carry a visible label or glyph and the history list is the table view.
- Dark (`#338CED`, `#00A888`, `#E5484D`, `#C98E0A` on `#14171A`): pass; worst pair `rangeLow`/`rangeHigh` ΔE 7.6 (deuteranopia), which is legal only with secondary encoding — the chevrons and text above are therefore mandatory, not decorative.

- `dataActivity` (2026-12-20, T10.17): the first proposal `#8E5CD9` / `#A37BEA` failed the colour-vision check against `dataInsulin` (ΔE 1.7 deuteranopia light, 1.1 protanopia dark), so the hue moved towards magenta-purple. Light `#9059AF`: contrast 4.8:1 on `#FBFBFA`, worst pair ΔE 8.4 across normal, protanopia, deuteranopia and tritanopia against `dataGlucose`, `dataInsulin` and `dataMeal`. Dark `#9E70BA`: 4.7:1 on `#14171A`, worst pair ΔE 8.5. `DdiaryDataColorsTest` re-checks both (at least 3:1 on the surface, ΔE at least 8); the line is never the only cue because the session span carries a type glyph.
- `dataSleep` (2026-12-22, T10.76): indigo, chosen by a search over hue and lightness so that the worst pair stays above ΔE 8 against `dataGlucose`, `dataInsulin`, `dataMeal` and `dataActivity` for normal vision, protanopia, deuteranopia and tritanopia. Light `#362BAD`: contrast 9.6:1 on `#FBFBFA` (10.0:1 on the theme surface `#FFFFFF`), worst pair ΔE 11.9. Dark `#9DA6D5`: 7.6:1 on `#14171A` (7.0:1 on the theme surface `#1B1F23`), worst pair ΔE 10.9. `DdiaryDataColorsTest` re-checks both against the theme surface (at least 3:1, ΔE at least 8, the same limits as `dataActivity`); the bar is never the only cue because the session is also described in text (accessibility text and the marker menu).

Any change to these hues re-runs the validator and updates this record.

## 3. Typography

System Roboto (no bundled font). Every numeric style enables tabular figures (`fontFeatureSettings = "tnum"`).

| Token | Material 3 base | Size / line height | Use |
| :--- | :--- | :--- | :--- |
| `valueHero` | `displayMedium` | 56 / 64 sp, tnum | Current glucose in the home header |
| `valueLarge` | `headlineMedium` | 28 / 36 sp, tnum | Input field value, fullscreen chart readout |
| `valueTile` | `titleLarge` | 22 / 28 sp, tnum | Stat tiles, timeline row value |
| `title` | `titleMedium` | 16 / 24 sp | Section and sheet titles |
| `body` | `bodyLarge` | 16 / 24 sp | Text, meal names |
| `label` | `labelLarge` | 14 / 20 sp | Buttons, chips, field labels |
| `meta` | `bodySmall` | 12 / 16 sp, tnum | Units, ages ("22 min"), timestamps, axis labels |

Units are set in `meta` next to the value, never inside it. Text scales with the system font size up to 200% (see the [`:ui-core` spec](../0006-ui-core.md)).

## 4. Spacing, Size, and Shape

- **Grid:** 4 dp. Steps: `space1` 4, `space2` 8, `space3` 12, `space4` 16, `space6` 24, `space8` 32.
- **Screen padding** 16 dp; **section gap** 24 dp; **tile gap** 8 dp. Home blocks (header, tiles, basal row, chart card) use `space2` gaps and `space3` × `space2` card padding instead of the section gap.
- **Touch target** at least 48 × 48 dp; primary actions 56 dp high.
- **Shapes:** chips and fields `small` (8 dp); tiles and cards `medium` (12 dp); bottom sheet top corners `extraLarge` (28 dp); dialogs `extraLarge`.

## 5. Edge-to-Edge and Insets

Android 15+ always draws edge to edge ([T10.21](../../tasks/C10/T10.21-manual-glucose-screen-status-bar-inset.md)). Rules:

1. Every screen sits in a `Scaffold`; the top app bar or header consumes `WindowInsets.statusBars`, the navigation bar consumes `WindowInsets.navigationBars`.
2. Scrolling content takes the `Scaffold` `innerPadding` as `contentPadding`, so the last row scrolls above the navigation bar instead of being cut off.
3. Bottom sheets and dialogs with text input apply `imePadding()`; the save action stays visible above the keyboard.
4. Backgrounds may draw behind system bars; text, numbers, and touch targets never do.
5. The fullscreen chart hides the system bars and restores them on exit.

## 6. Core Components

Level A components live in `:ui-core`; each takes only Level A data. `full` components extend through the slots in the [`:ui-core` spec](../0006-ui-core.md).

| Component | Anatomy | Notes |
| :--- | :--- | :--- |
| `GlucoseHeader` | A card centred on `valueHero` without a unit label + the trend arrow after it (only when the source or the app provides one); under them one small line with the unitless delta and, from 5 minutes, the age; an info button in the card's top-right corner whose popup shows the unit and the source name. Header, tiles, basal row and chart card share one card style (`surfaceContainer`, `medium`, `space3` × `space2` padding, `space2` gaps) | Age over 15 min shows the value in `onSurfaceVariant` with "stale" and a card with the age and source; over 1 hour the value is replaced by "—" and the card says "No CGM data for 3 h" with a link to data sources (a reading that old must not read as current). `full` slot: range badge (B), app-computed delta (B). |
| `StatTile` | `meta` label over `valueTile` value + `meta` secondary line | Home tiles: last insulin ("4 U · 22 min"), last meal ("45 g · 1 h 10 min"), insulin in 24 h. `full` adds IOB/COB (F) and TIR (B) tiles in the same grid. |
| `TimelineRow` | Leading type glyph in its data colour, value + unit, description, trailing time | One row per event in History (and the pre-EP03 Home list); the whole row opens the editor; merged for TalkBack. |
| `FavouriteChip` | ★ + name + count × unit + carbs | Shown first on an empty meal form; one tap fills the form, Save logs it. Pinned from a component's "☆ Favourite". |
| `ConfirmDialog` | M3 dialog naming the record | Used for delete, discard unsaved changes, and possible duplicate insulin; the safe choice is focused first. |
| `ValueInput` | Large numeric field (`valueLarge`) with the unit as a suffix | Numeric keyboard with decimal separator; validation text below; no steppers that suggest a dose. |
| `TimeChip` | "Now ▾" chip opening date and time pickers, plus `−60` `−30` `−10` min and "Now" chips on a new record (never in the future) and `−30` `−10` `+10` `+30` min chips in the editor | Shows the absolute time once changed. |
| `TypeTabs` | Segmented control at the top of the composer sheet | Meal · Insulin · Glucose; Activity reserved. Opens on Meal, because insulin mostly arrives from NFC pens later. |
| `ComponentRow` | Collapsed: one line with name, "2 × slice 35 g", texture if set, source, and carbs. Expanded (one at a time): name, source badge, count stepper, unit size (small, medium, large, or grams per unit; macros rescale), texture (liquid, soft, solid), macros per unit or per 100 g (toggle) | A mixed dish carries a "dish" mark and is never split. Source badge: history, library, AI, barcode, or manual. |
| `Disclosure` | Full-width row with a title, a one-line summary of what is set, and a chevron | Hides optional inputs (eating details); the summary keeps what is set visible while collapsed. |
| `FoodSuggest` | List under the meal description and the component search | Past meals first (a pick fills every component), then past components and the built-in food library; "Estimate with AI" and "Enter manually" close the list. |
| `PhotoThumb` | 44 dp rounded meal photo | Tap opens the photo full screen; stored on the phone only. |
| `RepeatChips` | Horizontally scrolling chips "Name · 45 g" | Recent meals; tap fills the meal form as a new entry at the current time. |
| `BasalReminderCard` | Card with the scheduled basal and one "Add basal" action | Appears one hour before each scheduled dose and disappears once a basal dose is logged for that window; opens the insulin form prefilled with the configured standard dose, still editable and saved only by the user. |
| `RangeChips` | `3h` `6h` `24h` `3d` single-select chips + "to now" + date picker | Above the chart. |
| `ChartMinimap` | Thin overview of the loaded 3 days with the visible window as a draggable frame | Below the chart. |

## 7. Chart Markers

- Glucose: 2 dp `dataGlucose` line; individual CGM points are not drawn below 6 h zoom.
- Insulin markers sit in a lane above the line, meals in a lane below it, each with a short `meta` label; markers are at least 8 dp and have a 48 dp hit area that opens the record.
- Manual fingerstick readings: hollow diamond at the value.
- `LO` / `HI` source values (outside the sensor range): a `meta` text label pinned to the chart edge; `IMPLAUSIBLE` values are not drawn ([EP03](../../epics.md#ep03--real-data--chart)).
- The plausibility out-of-range marker of manual readings stays the neutral outlined label from [UI spec 0001](0001-manual-glucose.md).
- Grid and axes use `outlineVariant` and `meta`; the y-axis is fixed per unit (mg/dL: 40–300, extends to fit; mmol/L: 2–17).
- Crosshair on press: vertical line plus a readout with time, value, and the events at that time.
- `full` overlays (target band, range-coloured segments, forecast band, What-if band, IOB/COB curves) are drawn only by `full` modules through the chart overlay slot.

## 8. Changing This Document

The owner approves changes to principles, colours, and the edition split. New components may be added by a screen spec task when they follow the principles above; the reviewer checks that no Level B/F token appears in `:ui-core`.
