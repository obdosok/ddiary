# ddiary Navigation Map

- **Status:** Approved by the owner (2026-12-14)
- **Scope:** destinations and entry points of every screen across all epics; detail for EP02–EP03, reserved places for later epics
- **Related:** [design system](design-system.md), [epics](../../epics.md), [docs/spec.md](../../spec.md)

Screen specs own each screen's content and states; this map owns where screens live and how they are reached. Levels follow [docs/spec.md](../../spec.md): Level A is in `store` and `full`; Level B/F elements exist only in `full` builds.

## 1. Bottom Navigation Bar

| Edition | Slots |
| :--- | :--- |
| `store` | Home · History · ＋ · Settings |
| `full` | Home · History · ＋ · Analytics · Settings |

- ＋ is the centre slot and opens the composer bottom sheet; it is not a destination.
- There is no separate chart tab: the chart lives on Home and opens fullscreen.
- The Analytics slot is absent from `store` at build time, not hidden.

## 2. Destinations

```
Home                                              EP02 (manual data) → EP03 (real data)
├─ GlucoseHeader: value · age · source arrow/delta                       A
│    └─ [full] app-computed delta, range badge                           B
├─ StatTiles: last insulin + age · last meal + age · insulin in 24 h      A
│    └─ [full] IOB · COB (F) · TIR (B)
├─ BasalReminderCard (about 1 h before the schedule)                      A  EP02
├─ Chart: RangeChips 3h/6h/24h/3d · to now · date · minimap · markers     A  EP03
│    ├─ marker tap → record editor
│    ├─ ⤢ fullscreen chart (landscape allowed)
│    └─ [full] target band (B) · forecast band + caption (F) · What-if strip (F)
└─ no Today feed: the list of events lives in History

＋ Composer (bottom sheet; GlucoseHeader stays visible above it)
├─ TypeTabs: Meal · Insulin · Glucose · Activity ([UI spec 0018](0018-activity-band-and-manual-activity.md), T10.75); opens on Meal  A
├─ Insulin: dose, bolus/basal, insulin type, injection site and side, TimeChip  A  EP02
├─ Meal: FavouriteChips and RepeatChips on an empty form, description with   A  EP02b
│    autocomplete (past meals, past components, food library), components as one-line
│    rows expanding to count × unit, unit size, texture, macros per unit or per 100 g;
│    "Meal details" collapsed: whole-meal portions ×N, duration; totals → kcal (deterministic)
│    └─ [EP04] photo · gallery · barcode · "Break down" → editable AI draft in the same form;
│       the meal photo stays on the phone as a thumbnail (form and History)
├─ Glucose (fingerstick): the EP01 form moves here                         A  EP02
└─ NFC pen tap on any screen → pen sheet: new pen · result · error (A, [UI spec 0009](0009-nfc-pen-scan-flow.md)) · [full, Later] meter calibration (F)

History                                                                   A  EP02
├─ 7 days, grouped by day, loads earlier days on scroll
├─ Search (meal text, event type)
├─ Record → editor (same form as the composer) + ±10/±30 min, injection site,
│   air-shot toggle, Repeat meal, Show on chart (EP03), Delete (confirmation + undo)
└─ [full] unexplained-rise categories                                     F

Analytics [full only]                                                     EP05
├─ TIR/TBR/TAR/GMI, 24 h AGP                                              B
└─ [Later] personal insulin timing, ISF                                   F

Settings                                                                  EP02
├─ Units · language · Food: favourites                                    A
├─ Insulins: catalog, basal schedule, injection sites and sides           A
├─ Data sources: local companion (EP03) · [Later] Nightscout/xDrip/Health Connect   A
├─ AI: provider and BYO key (EP04)                                        A
├─ [full] target range and alerts (B, EP05) · profile and model (F) · Libre 2 (F)
└─ [Later] widget, watch server · About and disclaimer

Outside the app: [Later] home-screen widget, watch. Notifications: basal reminder (A); alerts (B/F, full).
```

## 3. Rules

1. **One form per record type.** Creating and editing a record use the same form; the editor adds only edit actions (time shifts, air-shot, repeat, show on chart).
2. **The EP01 screen stops being the start screen.** In EP02 the manual glucose form moves into the composer and Home becomes the start screen; EP01 stays closed, so this is EP02 work.
3. **Home never scrolls** (exception: at a system font scale where the minimum chart height no longer fits, Home scrolls instead of clipping text). The header, tiles, basal reminder, and the whole chart fit one screen above the always-visible navigation bar; the chart takes the remaining height. Before EP03 Home shows the latest manual glucose reading in the header and the last few records in place of the chart.
4. **Back** from any destination returns to Home; back on Home exits. The composer sheet closes on back; whether entered values survive is decided in the composer screen spec.
5. **Deep links** (later): a notification opens Home or the prefilled insulin form; a chart marker or "Show on chart" opens Home's chart focused on that time.
6. **Changes** follow the [prototype change rules](prototype/README.md#change-rules); the prototype version that matches this map is v7.
