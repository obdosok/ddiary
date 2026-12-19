# ddiary UI Prototype

A clickable HTML prototype of the `store` and `full` editions for EP02–EP03, built on the [design system](../design-system.md) and the [navigation map](../navigation-map.md). Open [index.html](index.html) in a browser; the owner also has a private published copy.

- **Data:** generated sample values only, never real health data.
- **Fidelity:** Home, the composer, History, and the fullscreen chart are high fidelity; Settings is medium; Analytics is a placeholder for [T10.14](../../../tasks/C10/T10.14-screen-spec-level-b-analytics-and-alerts.md).
- **Switches:** edition (`store` / `full`), phase (EP02 without the chart / EP03), theme, and Level B/F labels. The What-if slider only draws a simulated band and starts at 0.

## Change Rules

The prototype is the approved visual reference for screen specs and UI tasks, so it changes the same way they do:

1. A design change is a prototype edit plus a row in the change log below, and the version label in the page is raised.
2. The owner approves each version; an unapproved version is a draft and is not linked from a `ready` task.
3. Screen specs link the prototype screen they implement (for example `index.html#history`) and name the version they follow.
4. A change that adds or removes behaviour (not only looks) also updates [docs/spec.md](../../../spec.md) first, as for any requirement.
5. When code differs from the approved version, either the code is a bug or the prototype and spec are updated first; the code never silently becomes the reference.

## Change Log

| Version | Date | Change | Approved |
| :--- | :--- | :--- | :--- |
| v1 | 2026-12-14 | First prototype: Home, composer, History, Settings, Analytics placeholder, fullscreen chart | reviewed with changes |
| v2 | 2026-12-14 | Home fits one screen with no vertical scroll (Today feed removed; History holds the list); meal form with components as count × unit (slice, piece, g) and macros per unit, dish portions ×N with slider, LLM "Break down" draft, meal photo thumbnail in the form and History; Delete with confirmation and undo | reviewed with changes |
| v3 | 2026-12-14 | Composer opens on Meal (Meal · Insulin · Glucose); per-component unit size (small, medium, large, or grams per unit, macros rescale); component search and description autocomplete from past meals, past components, and the built-in food library, with an LLM estimate as the fallback; macro source badge per component; tap a meal photo to view it full screen | reviewed with changes |
| v4 | 2026-12-14 | Meal form uses progressive disclosure: components are one-line rows that expand to count, unit size, texture (liquid, soft, solid), and macros; dish portions on one line; optional "Eating details" (meal duration) collapsed with a summary; Repeat chips only on an empty form | reviewed with changes |
| v5 | 2026-12-14 | Macros per unit or per 100 g toggle with conversion; LLM break-down keeps a mixed dish (soup) as one component marked "dish" and splits countable items (2 garlic buns); a past dish is found whole by component search | approved 2026-12-14 |
| v6 | 2026-12-14 | Fixes from a fresh-context UX review: forecast caption never includes the What-if dose (simulation on its own line, slider resets off Home); source and "trend from source" in the header; stale and no-data states (demo switch); basal card confirmed state; duplicate insulin prompt; favourites first on an empty meal form (hypo snack in 3 taps); discard confirmation and Save undo; −60/−30/−10 for new records; dish portions moved into "Eating details" with a visible "×N to the whole meal"; macro column labels and per-component per-100 g toggle; 56 dp Save, 48 dp hit areas; copy follows the glucose unit. Review items for screen specs: AI confidence and assumptions, re-run with clarification, offline or no key, record source in History, first-run and error states, TalkBack labels | approved 2026-12-14 |
| v7 | 2026-12-14 | Fixes from the v6 consistency audit: What-if redraws the simulated curve (line and band) with no simulated number (the midline was dropped by mistake and restored at the owner's request the same day) and is disabled when no forecast is drawn; forecast horizon 3 h; `store` header shows no trend or delta (the companion sends none; the app-computed trend is Level B in `full`); the forecast-model sentence in the meal form is `full`-only; the delete dialog no longer promises what a later NFC read does (open question 9); basal reminder appears 1 h before each scheduled dose and disappears once logged; injection side is a separate optional field | approved 2026-12-14 |
| v8 | 2026-12-15 | EP03 sync controls: Refresh in the stale and no-data header card; the local companion row in Settings → Data sources shows the sync status (connected with the last sync time, not responding, new installation found) with Refresh or Review; the new-installation confirmation dialog (a demo button in the top bar) | approved 2026-12-15 |
| v9 | 2026-12-17 | EP02b meal form: unit size chips (small, medium, large) appear only when the library gives grams for those sizes, otherwise a "grams in 1 unit" field (spec 3.2, D119); the unit chip of an expanded component opens the open unit list (built-ins or a typed unit such as "handful"); "Add the whole meal to favourites" in the editor of a saved meal, and a meal favourite on the empty form copies its components and portions; the launcher-shortcut promise is removed from the favourite toast | approved 2026-12-17 |
| v10 | 2026-12-18 | Home layout D ([D164](../../../journal.md)): the reading header is a card centred on the value with the arrow, and one small line under it with the 5-minute delta and the age only from 5 minutes (stale "stale · 22 min" in the warning colour); ⓘ in the card corner shows unit, source, age and trend origin; tiles in one row on the card background, "Last 24 h" counts bolus only; the basal reminder is a slim row with a text button; no span chips on the Home chart (they stay in fullscreen) and Now returns to 6 h ending now; the minimap shows clear midnight lines without dates plus meal and insulin marks | approved 2026-12-18 |
| v11 | 2026-12-18 | Chart Y axis ([D168](../../../journal.md)): the default top is 250 mg/dL and extends upwards in 50 mg/dL steps up to 500 only when a visible value is higher | approved 2026-12-18 |
| v12 | 2026-12-19 | NFC pen ([D200](../../../journal.md), [UI spec 0009](../0009-nfc-pen-scan-flow.md)): "NFC pen: hold" in the bar opens the pen sheet (reading, new pen with the insulin and import window, result with an air-shot switch per dose, already-in-diary rows, Undo import) and "error" shows the tag-lost state; Settings gains NFC pens (forget), the NFC default site row and the air-shot window | approved 2026-12-19 |
