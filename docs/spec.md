# ddiary Application Specification

> **Medical Disclaimer:** `ddiary` is a personal diary and tool for visualization, physiological modeling, and retrospective analysis of data for people living with Type 1 Diabetes (T1D). The application is **not a medical device**, does not provide clinical recommendations, and does not calculate automated insulin doses.

---

## 1. Purpose and Core Principles

`ddiary` brings together blood glucose data, meals, insulin injections, and related factors on a single unified timeline and helps the user:

- quickly view the current and historical glycemic picture (in the app, on a widget, and on a smartwatch);
- conveniently log events with minimal effort (including NFC smart pens, barcode scanning, basal reminders, and AI meal estimation from photos and text);
- analyze and forecast blood glucose dynamics in real time using a physiological model.

### Core Architectural Principles
- **Local-first:** all readings and events are stored locally on the device with unlimited retention; core features (diary, chart, history, model calculation, local watch server) work offline.
- **Extensible data sources:** adding new CGM sensors, third-party services, food databases, NFC devices, and smartwatch platforms must not require changes to chart or analytics logic.
- **Evolvable forecast model:** the mathematical/physiological forecasting model is isolated behind a versioned interface — allowing algorithm replacement, addition of new variables, and switching approaches without restructuring the database or UI.
- **Modularity for distribution (`store` and `full`):** edition separation is enforced at the Gradle module level — `:app-store` depends only on Level A modules (with no interpretation of glucose or insulin dose data), to be verified by a planned automated fitness check once the modules exist; see Section 9 for details.
- **Human-in-the-Loop:** any automated estimates (macros from photo/text via LLM, barcode lookup data, detected anomalies) are always presented to the user for review, refinement, and confirmation.

---

## 2. Glucose Data Ingestion, Calibration, and Chart *(Mixed: Levels A, B, F)*

### 2.1. Glucose Data Sources *(Mixed: Levels A, F)*
The system must support connecting multiple data sources with the ability to extend further:

1. **Google Health Connect (`BloodGlucoseRecord`) *(Level A)*:**
   - Android system health data aggregator; serves as the **primary glucose source for the `store` edition**.
2. **Direct/companion CGM integrations *(Level F, `full` only)*:**
   - Initial support: **FreeStyle Libre 2** (EU, and Libre 2 Plus when OOP2 supports it), read by `full` itself: NFC scan, the BLE minute stream, and decryption by the external OOP2 helper app; a sensor is started in LibreLink first. While `ddiary` holds the sensor, other apps (LibreLink, the companion) lose its live values and alarms. Every minute's factory value is kept in the Level F database; one reading per 5 minutes goes to Level A as source `cgm_direct`, labelled "factory" until meter calibration applies ([ADR 0011](adr/0011-direct-libre2-reading-with-oop2.md), [UI spec 0010](specs/ui/0010-direct-cgm-sensor.md)).
   - The architecture must allow adding other CGM systems without modifying the core display and analytics layers.
3. **Third-party services and apps *(Level A — display/storage only)*:**
   - **Local companion events API *(Level A)*:** read-only cursor-based journal served over loopback HTTP (`http://127.0.0.1:29863/api/v1/events`) by a separate local companion app on the same phone, supplying glucose, insulin, and meal events with revisions and deletions ([local-events-api-v1.md](specs/local-events-api-v1.md)).
   - **External APIs:** e.g., **Nightscout**.
   - **Android broadcast channels:** receiving data from apps that support broadcasting readings (e.g., **xDrip+**).
4. **Manual entry *(Level A)*:** fingerstick readings from a blood glucose meter (see Section 3.3).

> **Deduplication:** when multiple sources are used simultaneously (e.g., CGM + Nightscout / xDrip+), records preserve source provenance metadata (`source`, `externalId`) and are deduplicated cleanly. Display and analytics use one source at a time: the highest-priority automatic source, with another source filling only gaps of more than 15 minutes ([D233](journal.md)); all readings stay stored.

### 2.2. Storage, Plausibility, and Refresh Frequency *(Level A)*
- **Refresh frequency:** the chart updates as frequently as the connected sensor or data source allows; with "Background updates" on, both editions keep data current with the app closed: a foreground service with an ongoing notification syncs about 30 seconds after each new 5-minute reading, restarts after a reboot, and is turned off in Settings ([ADR 0009](adr/0009-background-service-and-tick.md), [UI spec 0015](specs/ui/0015-background-widget-and-notification.md)).
- **Retention depth:** local blood glucose history is stored on the device for an **unlimited period**.
- **Timestamps:** each reading stores the exact UTC timestamp and the local timezone offset at recording time (essential for accurate time-of-day analysis across travel and DST changes).
- **Glucose plausibility *(Level A)*:** the plausible blood glucose range is **30–500 mg/dL**.
  - **Automatic sensor sources:** out-of-range readings are stored with status `IMPLAUSIBLE` and hidden from the chart, analytics, and forecast.
  - **Manual entry:** readings are never hidden. A positive finite value outside the range requires explicit confirmation at entry, is stored with status `OUT_OF_RANGE`, is included like any other reading, and is shown with a distinct neutral marker that does not interpret the value.
  - Sensor `LO` / `HI` readings are stored and shown on the chart as distinct markers.

### 2.3. Chart Display, Current Trend, and Navigation *(Mixed: Levels A, B, F)*
- **Current reading, delta, and trend:**
  - *(Level A)* displays the current glucose value; delta and trend are shown **only when the source provides them**.
  - *(Level A)* the source and the age of the current reading are always shown. A reading older than **15 minutes** is shown as stale, and after **1 hour** the value is replaced by "—" with a "no data" note and a link to the data sources. This is a passive display of reading age, not the Level B "No glucose data" alert (Section 5.1). Before glucose ingestion exists (EP03), the header shows the latest manual reading.
  - *(Level B, `full` only)* displays app-computed 5-minute delta and trend (in the app's global units, e.g. `+0.2 mmol/L` or `-4 mg/dL`) when not provided by the source, plus target range lines on the chart.
- **Default window *(Level A)*:** the Home chart opens on the last **6 hours** (plus the forecast area in `full`); 3 hours, 24 hours, and 3 days are one tap away, and the minimap always covers the loaded 3 days.
- **Zooming *(Level A)*:** smooth **pinch-to-zoom** scaling is supported for detailed inspection of individual hours or an overview of the full window.
- **Event markers:**
  - *(Level A)* bolus and basal insulin, meals, and manual glucose readings are displayed directly on the chart timeline as distinct, visually recognizable icons.
  - *(Level F, `full` only)* flagged unexplained-rise events are displayed on the chart timeline.
- **Physical activity *(Level A)*:** physical activity data is displayed as a **separate line on the chart** along the same timeline to visually correlate exercise with glucose dynamics (see Section 3.5).
- **Navigating to older dates *(Level A)*:** jumping to an event from history older than 3 days automatically loads data for the target day (see Section 4.3).

### 2.4. Calibrating a New Sensor with a Glucometer *(Level F, `full` only)*
The app allows calibrating readings of a new (or current) CGM sensor using fingerstick glucometer measurements.

#### Calibration Rules *(owner, [D205](journal.md), [D210](journal.md); [research 0008](research/0008-libre2-meter-calibration-backtest.md))*
- **Default factory, optional meter correction:** the Libre 2 factory value is shown as is until a fingerstick corrects it; the correction is on by default and can be turned off in Settings → Sensor.
- **Bound to the sensor session:** a new sensor starts with no correction and inherits nothing from the previous one.
- **Offset, not a fitted line:** the latest accepted fingerstick sets an offset that fades over the following hours and also corrects the 2 hours before it; no slope is fitted (the owner's data show no slope to learn, `observation`).
- **Interstitial lag:** CGMs measure interstitial glucose with a **5–15 minute** delay to capillary blood (`research`); a fingerstick taken during a fast rise or fall is shown but not used.
- **Transparency and reversibility:** the factory value is kept, the sensor screen shows what each fingerstick did, and any one can be excluded, which recomputes the values it changed.
- Numbers and rules: [`:calibration` module spec](specs/0010-calibration.md).

### 2.5. Home Screen and Navigation *(Mixed: Levels A, B, F)*
- **Navigation *(Level A)*:** a bottom bar with Home, History, ＋ (the composer, Section 3.6), and Settings; `full` adds Analytics *(Level B)*. Home is the start screen and fits one screen without scrolling (except at large system font scales).
- **Home *(Level A)*:** the current reading header (Section 2.3), stat tiles, the basal reminder (Section 3.1.4), and the chart. Before the chart exists (EP03), Home shows the three latest records and a link to History.
- **Stat tiles *(Level A)*:** last insulin dose with its age, last meal carbohydrates with its age, and the insulin total of the last 24 hours (the plain sum of logged doses, air shots excluded; a display, not an assessment — [D118](journal.md)).
- **`full` tiles:** IOB and COB *(Level F)*, time in range for 24 hours *(Level B)*.

---

## 3. Event Logging (Manual Input, Automatic Capture, and Reminders) *(Mixed: Levels A, F)*

All events are persisted in the local database and displayed both in the history feed and on the chart as distinct icons.

### 3.1. Insulin: Bolus, Basal, and NFC Smart Pens *(Level A)*

#### 3.1.1. Record Fields *(Level A)*
- date and time of injection;
- insulin type (bolus or basal — selected from the catalog in Settings, see Section 5.2);
- dose in units (U);
- data provenance (`manual` / `nfc` / `local_companion`, plus `externalId` for deduplicating repeated pen scans or companion revisions);
- **injection site** *(optional)* — built-in values `abdomen`, `arm`, `thigh`, extensible like `SourceId` (not a closed enum) so custom sites and lipodystrophy zones can be recorded; optional so older records and NFC-read records remain valid. An optional **side** (`left` / `right`) is stored next to the site, so rotation can be reviewed per site and side ([D118](journal.md)). For NFC-read injections, if the user configured an optional **"Default injection site"** in Settings (unset by default), NFC imports apply it; otherwise `site = null`. The site can be edited or cleared later in History;
- **"Air shot" (priming)** flag — a boolean attribute marking priming shots that were not injected into the body.

#### 3.1.2. Reading Smart Insulin Pens via NFC *(Level A, mandatory feature)*
- The app supports direct reading of injection history from smart insulin pens via phone NFC (e.g., NovoPen 6 / NovoPen Echo Plus and other compatible models behind a platform adapter abstraction).
- **Reading:** while ddiary is on screen, holding the pen to the phone reads its dose log (NovoPen 6 / Echo Plus keep the last 800 doses); nothing is read while ddiary is closed, and there is no tap-to-launch ([ADR 0010](adr/0010-nfc-smart-pen-reading.md), [D200](journal.md)). A dose's time is computed from the phone's clock at read time, because the pen keeps only a relative counter ([research 0007](research/0007-novopen-nfc-protocol-and-licensing.md)).
- **Pen and insulin:** the pen does not know which insulin it holds. The first read of a new pen asks which catalog insulin (bolus or basal) is in it and remembers it by the pen's serial; Settings → Data sources → NFC pens changes the insulin or forgets the pen (doses already saved stay).
- **Import window:** the first read of a new pen imports the doses of the last 7 days (default) or all doses in its memory, as the user chooses; later reads import every dose not yet in the diary.
- **Saved at once:** doses are written when the read completes, through the single insulin write path; a result sheet lists the new doses with an air-shot switch per dose and offers "Undo import", which deletes those new doses like a delete in History, so a later read does not bring them back ([UI spec 0009](specs/ui/0009-nfc-pen-scan-flow.md)).
- **Deduplication:** repeated reads of the same pen are deduplicated by pen serial, the pen's relative time, and dose; a pen dose the user deleted never returns on a later read (Section 4.3).
- **Already in the diary:** a pen dose of the same units (within 0.05 U) within ±3 minutes of an active, non-air-shot dose of the same insulin category from another source (the local companion, manual entry) is not added and is shown as already in the diary, because the companion exports pen doses without the pen serial ([D200](journal.md)).

#### 3.1.3. Air Shot / Priming Handling *(Level A — data hygiene)*
- Automatic air-shot detection is **data hygiene (Level A)**: it marks priming shots that did not actually happen as patient injections rather than interpreting doses.
- **Automatic detection (NFC pen reads):** a dose of **at most 2 U** followed by a larger dose from the same pen within the air-shot window (default **2 minutes**, settable to 1, 2, 3, or 5 minutes in Settings) is an air shot, and so is a sequence of such doses before the larger one; pens store flow checks as ordinary doses and a typical flow check is about 2 U (`research`, [research 0007](research/0007-novopen-nfc-protocol-and-licensing.md); [D200](journal.md)). Manual entries are never flagged automatically. These preliminary doses:
  - **are saved to the database** (for a complete audit trail and transparency so dispensed pen insulin is never silently lost);
  - are automatically flagged as **"Air shot"**;
  - **are excluded from all calculations** (IOB, forecasting, daily ISF, and personal timing calculations in `full`).
- **Manual override:** for any insulin injection (whether read via NFC, imported from the local companion app, or entered manually), the user can manually toggle the **"Air shot"** flag on or off.
- **Imported priming records:** `prime` insulin events from the local companion events API ([local-events-api-v1.md](specs/local-events-api-v1.md)) are stored with `is_air_shot = true`; all calculations exclude priming shots solely via `is_air_shot` (`PRIME` category is informational).
- *Implementation note:* the air-shot window is a Level A setting (`user_settings`); the detection rule is a pure `:core:domain` function with the window as a parameter.

#### 3.1.4. Basal Insulin and Persistent Reminder Button *(Level A)*
- One of the supported insulin types is **basal insulin**.
- In Settings, the user can configure the basal schedule and frequency, for example:
  - **1 time per day** (e.g., Lantus, Toujeo, Tresiba — specifying usual time and standard dose);
  - **2 times per day** (e.g., Protaphane, Levemir — specifying two scheduled times and doses).
- **"Don't forget to inject" workflow:**
  - Approximately **1 hour** before the scheduled injection time, a prominent **"Add basal injection"** button appears in the app (optionally accompanied by a local notification).
  - The button **remains pinned in the UI** until the user confirms the injection (manually via the button, by scanning a basal NFC pen, or when an imported basal dose from any source is recorded). This reduces the chance of missing a dose or forgetting whether it was already taken.
  - Once tapped (with the option to adjust dose and time), the injection is saved to history, shown as a distinct icon on the chart, and the button disappears. Each scheduled dose has its own window, so a 2-times-per-day schedule shows the button before each dose.
- **Possible duplicate insulin:** saving a **new** manual bolus or basal with the same category and dose within 45 minutes of an existing one (manual or from an NFC pen) asks a neutral question ("looks like a repeat; save another record?") before saving. Edits and imported records are not checked.

### 3.2. Meals *(Level A)*
Multiple ways of entering nutritional information (macros and calories) are supported:

1. **LLM estimation (from photo and/or text description):** see dedicated Section 7.
2. **Label: barcode scanning, or a photo of the nutrition table** (the photo is read by the LLM, Section 7.1, when the barcode is unknown or there is none):
   - **Primary provider:** **Open Food Facts** (open, free database with the largest international barcode coverage).
   - **Architecture with fallback/additional providers:** integration sits behind a common barcode lookup interface (`BarcodeFoodLookup`), allowing alternative sources when a product is missing from Open Food Facts:
     - **FoodRepo** — open REST API under an open license, strong European (particularly Swiss) market coverage;
     - **OpenNutrition** — open-source database (ODbL license) combining USDA, CNF, and Open Food Facts;
     - **USDA FoodData Central API** — free public US API, strong for generic foods and some branded barcodes;
     - **Edamam / Nutritionix** — commercial APIs with limited free tiers (future option).
   - After retrieving macros per 100 g, the user enters the portion weight and can adjust values before saving.
3. **Manual macro entry and composite meals:**
   - a meal can consist of a single dish or **multiple components** (e.g., breakfast: fried eggs + bread + beans);
   - each component specifies a quantity in natural units (**pieces / slices** — e.g., number of eggs, slices of bread — or **grams** relative to per-100 g values for sides like beans or potatoes) and **macros per unit**;
   - default macros per standard unit (1 egg, 1 slice of bread, 100 g of staple foods) are stored in an **embedded local database** in the app and can be supplemented from external APIs;
   - macros of a counted component can be viewed and entered either per unit or per 100 g (converted through the unit's grams), so label values can be typed as printed;
  - units are an open list with built-in values (grams, millilitres, piece, slice, portion, cup, and others), extensible like `SourceId`, so a user unit such as "handful" can be recorded ([D119](journal.md));
  - each component's unit size can be changed to grams per unit, and its macros per unit rescale proportionally; small, medium, and large sizes are offered only where the food source gives grams for them ([D119](journal.md));
  - each component keeps where its macros came from (manual, history, library, barcode, LLM, or label), and a mixed dish such as soup can be one component marked as a dish;
  - the meal description and the component search suggest past meals (a pick copies every component), past components, and the embedded library, so macros fill in without typing; an LLM estimate of a single component (text only, Section 7) is the fallback when nothing matches;
  - optional **eating details**, hidden by default: how long the meal lasted (at once, about 15, about 30, or 45+ minutes) and each component's texture (liquid, soft, or solid; prefilled from the library when known). Not set means unknown and is never filled with a default; imported meals have none. Liquids raise glucose faster and solids with a lag (`research`, [research 0011](research/0011-meal-absorption-for-the-forecast.md)); the size of that shift and any duration effect are `hypothesis`, and the model uses them only after the T09.1 backtest ([D330](journal.md)); recording them is Level A, and any use in the model is Level F (open question 10);
  - a **whole-meal portion factor** (for example ×1.5) scales every component with proportional recalculation of macros; the factor is stored with the meal, shown in History, and kept by Repeat;
   - whenever macros are edited manually (as a whole, per component, or via the portion slider), calories are **recalculated automatically** using the deterministic formula: `kcal = carbs × 4 + protein × 4 + fat × 9`.

4. **Imported meals (local companion events API):** meals imported from the local companion app ([local-events-api-v1.md](specs/local-events-api-v1.md)) preserve verbatim `text`, optional `carbs_g` together with `carbs_source` (`manual | preset | llm | anchor` or absent — never fabricating `0 g` when absent), and optional `analysis` as opaque text (not a structured contract).

- **Chart display:** distinct meal icon anchored to the event timestamp.
- **Meal photos:** up to 3 photos taken or picked for a meal ([D187](journal.md)), in capture order, stay on the phone with the meal as thumbnails in the meal form; the first is the cover shown in History; it is never sent anywhere except with the user's own LLM analysis request for that meal (Section 7). Repeat never copies the photo; a photo is added when the meal is edited ([D119](journal.md)).

### 3.3. Manual Glucose Entry (Glucometer) *(Level A; calibration flag is Level F, `full` only)*
- **Record fields *(Level A)*:**
  - date and time of measurement;
  - blood glucose value in the app's current global units (`mg/dL` or `mmol/L`, stored canonically in `:core:domain` / `:core:data` with an explicit domain type);
- **Calibration link *(Level F, `full` only)*:** optional "Use for sensor calibration" flag (see Section 2.4). The link between a manual reading and a calibration point is stored in the **Level F database** (never in Level A tables).
- **Chart display *(Level A)*:** distinct manual-reading icon/marker, visually distinguishable from the continuous CGM curve.

### 3.4. Automatically Detected Unexplained Rise Events *(Level F, `full` only)*
- **Trigger:** if real-time analysis detects that the glucose curve has been **steadily rising for 30 minutes** without an apparent cause (no logged meal or other explaining event; exact quantitative criteria for "steady rise" to be defined separately), the app automatically creates a marker event on the chart and in history.
- **User classification:** the user can open this event and select a category:
  - **Forgotten meal** (with an option to quickly enrich/convert it into a meal entry);
  - **Dawn phenomenon**;
  - **Anomaly** (e.g., stress, illness, hormone surge);
  - **"Don't know"**.
- The saved category aids retrospective review and allows excluding anomalous episodes from automated model calculations.

### 3.5. Physical Activity *(Level A)*
- Physical activity data (from Google Health Connect — heart rate, steps, workouts, etc.) is collected into the local database and displayed as a **line on the chart** synchronized with the glucose curve.
- This allows visually assessing how exercise affects glucose drops/rises and shifts in insulin sensitivity (ISF).
- The composer keeps a reserved **Activity** tab for manual activity records; their fields, and any use of activity in the Level F model, are open question 11.

### 3.6. Composer (＋) *(Level A)*
- One composer sheet records a meal, insulin, or a manual glucose reading; it opens on Meal. Each record type has one form, used both for new records and for editing from History.
- **Time:** a new record starts at the current time; quick buttons set it **10, 30, or 60 minutes earlier** for logging after the fact, and exact date and time can be picked. A new record is never in the future. Editing shifts by 10 and 30 minutes (Section 4.3).
- **Favourites:** the user pins any component or whole meal as a favourite; favourites are shown first on an empty meal form, so a known snack (e.g. glucose tablets) is logged with ＋, the favourite, and Save. A launcher shortcut to favourites comes later ([D119](journal.md)). The app never suggests an amount or labels a favourite by glucose state.
- **Unsaved changes:** closing the composer with changes asks for confirmation; Save is followed by a short "Undo" that removes a new record or restores the previous values of an edited one.

---

## 4. History Page (Event List) *(Level A; unexplained-rise entries are Level F, `full` only)*

### 4.1. Display and Data Loading *(Level A)*
- **Default period:** opening the history page displays records from the last **7 days**.
- **Contents:** events and manual glucose readings only; continuous sensor readings appear on the chart, not in History ([D118](journal.md)).
- **Load on scroll:** scrolling down (to earlier dates) automatically loads previous days from the local database (pagination / infinite scroll).

### 4.2. Search *(Level A; unexplained-rise categories are Level F, `full` only)*
- The history page provides **search** across saved events (meal descriptions/text, event type; in `full` also unexplained-rise categories).

### 4.3. Actions on Records *(Level A; unexplained-rise edits are Level F, `full` only)*
- **Editing:** any record can be opened and edited directly from the history page (including toggling the "Air shot" flag on insulin, editing meal components and macros with automatic kcal recalculation, and in `full` changing an unexplained-rise category); changes immediately reflect in the list, chart, and model calculations.
- **Quick meal-time shift:** when editing a record in history, quick buttons shift the timestamp **forward/backward in 10-minute and 30-minute steps**; a new record has its own quick buttons (Section 3.6).
- **Repeat meal:** any meal in history offers a **"Repeat meal"** action that creates a new entry at the current time with the same components and macros, allowing immediate portion adjustment (including the whole-meal portion factor with proportional macro and kcal recalculation).
- **Show on chart:** any event offers a command to jump to that moment on the chart. If the event is older than the current 3-day chart window, the app automatically loads glucose and event data for the required day and focuses the chart on the selected event.
- **Delete:** any record can be deleted from History through the record editor, or from the editor, after a confirmation dialog that names the record; a short "Undo" follows the deletion and restores the record. History rows have no delete action of their own. A deleted imported record never comes back on a later sync: the app keeps a local deletion marker by source and external ID, and only Undo restores it; a deletion sent by the source itself is applied as is ([D135](journal.md)).

---

## 5. Settings Screen *(Mixed: Levels A, B, F)*

The app includes a dedicated Settings screen managing units, the insulin catalog, basal schedule, notifications, local watch server, and physiological model parameters.

### 5.1. Global Units, Target Range, and Language *(Mixed: Levels A, B)*
- **`mg/dL` ↔ `mmol/L` toggle *(Level A)*:** conversion factor `1 mmol/L = 18.0182 mg/dL` (as in `GlucoseValue`). Applies **globally** across the entire app: chart, history feed, manual input fields, widget, and (in `full`) model parameters and forecasts.
- **Target range and thresholds *(Level B, `full` only)*:** configuration of target level (reference ~100 mg/dL), **lower bound (hypoglycemia threshold)** for alerts, and upper bound.
- **"No glucose data" alert *(Level B, `full` only)*:** fires a local notification when no new glucose reading arrives for `N` minutes. Default `N` is **20 minutes**, user-configurable from **15 to 60 minutes**; it cannot be turned off or paused and repeats at most every 45 minutes ([D330](journal.md)). Kept in Level B (`full` only) for now; moving it to Level A depends on the store/MDR research ([Research 0002](research/0002-store-editions-mdr.md)).
- **Interface language *(Level A)*:** app language selection (see Section 8.3).

### 5.2. Insulin Catalog and Basal Schedule *(Mixed: Levels A, F)*
- *(Level A)* Pre-populated list of **5 popular rapid/ultra-rapid insulins** with manufacturer-stated timings (used as starting defaults in `full` before personal statistics accumulate):

| Insulin | Active Substance | Onset | Peak | Total Duration (DIA) |
| :--- | :--- | :--- | :--- | :--- |
| **Fiasp** | Faster-acting insulin aspart | ~5 min | 30–90 min | 3–5 h |
| **Lyumjev** | Insulin lispro-aabc | ~5–10 min | 60–180 min | 3–5 h |
| **NovoRapid** | Insulin aspart | 10–20 min | 60–180 min | 3–5 h |
| **Humalog** | Insulin lispro | 10–20 min | 30–120 min | 2–5 h |
| **Apidra** | Insulin glulisine | 10–20 min | 60–90 min | 3–5 h |

- *(Level A)* Support for **basal insulins** (e.g., Lantus, Toujeo, Tresiba, Protaphane, Levemir) with frequency configuration (1 or 2 times per day), scheduled injection time(s), and standard dose for the reminder button (see Section 3.1.4).
- *(Level A)* Users can **add custom insulin types** and manually set or edit their timings.
- *(Level A)* **Injection sites:** users can define custom injection sites, mark zones with lipodystrophy (e.g., part of the abdomen) as separate sites, and optionally configure a **Default injection site** for NFC pen imports (unset by default).
- *(Level A)* **NFC pens:** the pens read so far (model, the last digits of the serial, the insulin, the last read time), with change insulin and forget pen; and the **air-shot window** (Section 3.1.3).
- *(Level F, `full` only)* For each bolus insulin, personally calculated timings are displayed alongside manufacturer/manual values.

### 5.3. User Profile, Model Parameters, and Integrations *(Mixed: Levels A, F)*
- **Body weight** (and optionally age) *(Level F, `full` only)* — used to calculate starting carbohydrate impact factor and starting ISF.
- **"Quiet time" of day for ISF calculation *(Level F, `full` only)*** — default **04:00** (user-configurable).
- **Manual override of model coefficients *(Level F, `full` only)*:** ISF (takes priority over calculated), carbohydrate impact factor, gastric emptying rate (kcal/hour), and "carb sieve" parameters.
- **Integrations and services *(Level A; direct CGM is Level F, `full` only)*:** connecting the local companion events API / Health Connect / Nightscout / xDrip+ broadcast (and direct CGM in `full`), enabling and setting the port for the local watch server (Section 8.2), selecting an LLM provider, and securely storing the BYO API key (Android Keystore).

---

## 6. Physiological Model, Forecasting, Live Analysis, and Analytics *(Levels B and F, `full` only)*

### 6.1. Model Goal and Concept *(Level F, `full` only)*
The goal for a person with T1D is to keep the blood glucose curve as flat as possible around the target level (approximately **100 mg/dL** / **~5.5 mmol/L**). The physiological model forecasts expected blood glucose dynamics based on two fundamental criteria:

1. **Amplitude (quantitative balance):** the total amount of ingested carbohydrates and injected insulin determines how closely they balance each other overall.
2. **Timings (time dynamics):** the insulin action profile (onset, peak, visible fade-out, tail) versus the rate of blood glucose rise from ingested food (its composition, calories, and volume). Timing mismatch is critical: if insulin acts faster than food is absorbed, hypoglycemia occurs even when the total insulin dose quantitatively matches the carbohydrates eaten.

### 6.2. Automatic Personal Insulin Timing Estimation *(Level F, `full` only)*
As data accumulates in the local database, the app automatically calculates a personal action profile for each bolus insulin used, broken down into **4 independent phases**:

1. **Onset of action:** determined from injections preceded by a **relatively flat** glucose curve (no confident upward or downward trend; exact flatness thresholds to be defined separately), marked as the moment the curve turns downward after injection. Aggregated across all qualifying injections in the database.
2. **Peak action:** the moment of maximum rate of glucose drop — the largest negative delta $\Delta BG$ across **5-minute intervals** before the drop begins to decelerate.
3. **Visible duration:** the period over which the drop gradually fades out and the insulin's effect on the curve becomes virtually unnoticeable.
4. **Tail:** the remaining **10–20%** of total insulin action after the visible phase that is barely discernible on the chart yet continues to exert a mild background effect.

> **Independent parameter estimation:** each phase is computed **independently** of the others. For example, if onset in a specific injection is masked by a concurrent meal but the peak drop is clearly visible, that episode is excluded from onset estimation yet still contributes to peak statistics.
>
> **Per-site estimation:** insulin timings are estimated per injection site, because absorption differs between abdomen, arm, and thigh and is altered in lipodystrophy zones. While a site has too few qualifying episodes, the model falls back to the all-sites estimate.

### 6.3. Carbohydrate Impact Factor (Effect of 1 g of Carbs on Blood Glucose) *(Level F, `full` only)*
The carbohydrate impact factor ($K_{\text{carb}}$) represents how much blood glucose rises per **1 g of absorbed carbohydrates**. It is a constant (or very slow-changing parameter) driven primarily by the user's **body weight**.

#### Physiological Basis (Compartmental Mass-Balance Model)
In T1D physiological models (Hovorka, Dalla Man / Padova), the blood glucose concentration rise $\Delta BG$ from carbohydrate mass $D$ (g) is governed by the glucose distribution volume $V_d$ (extracellular fluid volume) and systemic bioavailability $f$:

$$\Delta BG = \frac{D \cdot f}{V_d}, \quad V_d \approx c \cdot BW$$

where $BW$ is body weight (kg), $c \approx 0.19\text{–}0.27\text{ L/kg}$, and $f \approx 0.80\text{–}0.90$. Because $V_d$ scales linearly with body weight, the glucose rise per 1 g of carbohydrates is inversely proportional to body weight.

#### Practical Starting Formula and Empirical Reference Table
For initial estimation from body weight ($BW$ in kg) with $f \approx 0.80\text{–}0.85$ and $c \approx 0.25\text{–}0.27\text{ L/kg}$:

$$K_{\text{carb}}\ [\text{mg/dL per 1 g}] \approx \frac{280\text{–}300}{BW_{\text{kg}}}, \qquad K_{\text{carb}}\ [\text{mmol/L per 1 g}] \approx \frac{15.5\text{–}16.5}{BW_{\text{kg}}}$$

| Body Weight | Approximate Rise per 1 g of Carbs (`mg/dL`) | Approximate Rise per 1 g of Carbs (`mmol/L`) |
| :--- | :--- | :--- |
| `< 27 kg` (children) | `6.0 – 10.0 mg/dL` | `0.33 – 0.55 mmol/L` |
| `27 – 45 kg` | `~5.0 mg/dL` | `~0.28 mmol/L` |
| `46 – 73 kg` | `~4.0 mg/dL` | `~0.22 mmol/L` |
| `74 – 100 kg` | `~3.0 mg/dL` | `~0.17 mmol/L` |
| `> 100 kg` | `1.0 – 2.0 mg/dL` | `0.06 – 0.11 mmol/L` |

*(In classical models, the relationship $K_{\text{carb}} = \text{ISF} / \text{ICR}$ also holds.)*

The user can always override the calculated coefficient manually in Settings.

### 6.4. ISF (Insulin Sensitivity Factor) *(Level F, `full` only)*
ISF indicates how much blood glucose is lowered by **1 U of rapid-acting insulin**.

- **Starting value and priority:** before sufficient history accumulates, a population-average default (or weight/age estimate) is used. **A manually entered ISF always takes priority** over the calculated value.
- **Daily calculation algorithm:** a "quiet time" anchor is chosen (default **04:00**, configurable) when no active meal or recent bolus is present. For a 24-hour window between yesterday's and today's anchor points:
  $$\text{ISF}_{\text{day}} = \frac{BG_{\text{start}} + C_{\text{day}} \cdot K_{\text{carb}} - BG_{\text{end}}}{I_{\text{day}}}$$
  where $C_{\text{day}}$ is total carbohydrates eaten during the day (g), and $I_{\text{day}}$ is total rapid-acting insulin injected during the day (U, **excluding "Air shot" doses**).
- **Example:** $BG_{\text{start}} = 6.5\text{ mmol/L}$, $BG_{\text{end}} = 8.0\text{ mmol/L}$, $C_{\text{day}} = 200\text{ g}$, $I_{\text{day}} = 35\text{ U}$, $K_{\text{carb}} = 0.23\text{ mmol/L/g}$ → $(6.5 + 46.0 - 8.0) / 35 = 44.5 / 35 \approx \mathbf{1.27\text{ mmol/L/U}}$.
- **Rolling window and analytics:** the calculated ISF is taken as a **7–10 day rolling average** (since illness and stress decrease sensitivity, while exercise and movement increase it). Day-to-day ISF trends are additionally displayed to the user as an indicator of how their body is currently responding to insulin.
- **Per-site estimation:** ISF is estimated per injection site, because absorption differs between abdomen, arm, and thigh and is altered in lipodystrophy zones. While a site has too few episodes, fall back to the all-sites estimate.

### 6.5. Gastric Emptying Rate and "Carb Sieve" *(Level F, `full` only)*
- **Energetic gastric emptying rate (kcal/hour)** and **"carb sieve"** parameters are configured manually in the initial phase, using population-average defaults.
- Automatic personal calibration of these parameters is planned for later stages.
- **Research ([0011](research/0011-meal-absorption-for-the-forecast.md)):** a steady 120–180 kcal/hour suits liquid carbohydrate (`research`); a constant kcal queue for mixed solid meals and the carb sieve are `hypothesis` and enter only as optional engine variants compared in the backtest; the default meal timing is a carbohydrate speed class from measured T1D curves ([D324](journal.md)).

### 6.6. Forecast Curve and "What-if" Mode (Insulin Injection Simulator) *(Level F, `full` only)*
- **3–4 hour forecast with confidence band:** the model builds a blood glucose forecast curve for **3–4 hours ahead** based on current CGM/glucometer readings, active insulin (IOB), and absorbing meals (COB / gastric emptying and absorption dynamics). The forecast line is rendered **with a confidence band (corridor)** that visually reflects growing uncertainty over time.
- **Curve continuity and inertia:** the forecast curve starts from the current CGM value and trend and has inertia. It never reverses direction abruptly — for example, when the model says carbs are already absorbed and insulin is near peak action but glucose is still rising, the curve turns smoothly rather than at a sharp angle.
- **"What-if" mode (insulin injection simulator):**
  - An interactive simulation control on the chart presented as a **slider from 0 to 10 U of insulin** that **always starts at 0**.
  - Moving the slider recalculates and draws only the hypothetical forecast curve band in real time using the currently active model and user parameters (ISF, insulin timings, current IOB/COB).
  - **Hard safety limits:** the UI never highlights or selects a "best" dose, never recommends a dose, and **never copies the slider value into the diary**.
- **Slow-meal dip:** with a slow meal (e.g. 80 g carbohydrate of buckwheat with fatty chicken and salad) insulin given at once outpaces the carbohydrates and glucose dips to a hypo after about 40 minutes (`observation`, owner, [D330](journal.md)). The forecast and What-if must show such a dip from the meal's speed class and the insulin curve, visually only, with no dose or timing advice; the curve side is coordinated with the model lead (open question 10.12).
- Both the forecast model and "What-if" mode are strictly for visual modeling and retrospective self-analysis and are not a bolus calculator or medical recommendation.

### 6.7. Live Analysis and Hypoglycemia Risk Notifications *(Level F, `full` only)*
- Data is analyzed **in real time** as each new CGM reading arrives.
- **Predictive hypoglycemia notification:** if the forecast curve crosses the user's configured **lower bound** within the next **20–30 minutes**, the app sends a system notification warning of impending hypoglycemia risk (showing current glucose, forecasted level, and time until threshold crossing).
- **Night gentle mode:** between 0 and 7 h local time the predictive alert first vibrates briefly and escalates to the full alarm if not acknowledged within 5 minutes, as in diapilot ([D330](journal.md)); a confirmed low is always the full Level B low alert.
- The 30-minute unexplained rise detector runs in the same live loop (see Section 3.4).

### 6.8. Architectural Extensibility of the Forecast Model *(Level F, `full` only)*
The physiological model described above is the **first implementation**, not a hard-coded standard. The `:forecast` and `:model` modules must allow the model to evolve cleanly:

- **Pluggable engine behind a unified interface (`GlucoseForecastEngine`):** chart UI, notifications, and retrospective analytics depend only on an abstract contract: `input snapshot + configuration → forecast curve (time points + metadata/confidence)`.
- **Extensible input variables (`ForecastContext`):** the engine receives a structured snapshot of events (glucose, bolus and basal insulin, meals with macros, physical activity, user profile) that can be extended with new signals (e.g., heart rate, stress, sleep, time of day, temperature, anomaly tags) without breaking existing implementations.
- **Versioned and flexible model parameters:** model-specific parameters (ISF, $K_{\text{carb}}$, gastric emptying, carb sieve, timings, and any future coefficients) are stored in a versioned/extensible structure tagged with model identifiers (`modelId`, `modelVersion`), decoupled from rigid diary table columns.
- **Support for alternative approaches:** multiple engines can be plugged in and compared in parallel — e.g., refined compartmental models, hybrid/ML models, or personalized regressions — and evaluated retrospectively on the user's local history (backtesting).

### 6.9. Mandatory Glycemic Analytics: TIR / TBR / GMI and AGP *(Level B, `full` only)*
Within the analytics module (`:insights`, Level B, available exclusively in the `full` edition), the app calculates and displays standard glycemic metrics over a selectable period (e.g., 7 / 14 / 30 / 90 days):

- **TIR (Time in Range)** — percentage of time within the target range (along with Time Above Range — TAR);
- **TBR (Time Below Range)** — percentage of time below the lower bound (hypoglycemia, including severe hypoglycemia);
- **GMI (Glucose Management Indicator)** — estimated average glucose indicator derived from CGM data;
- **AGP (Ambulatory Glucose Profile)** — 24-hour overlay chart displaying the median (50th percentile) and percentile bands (25th–75th and 5th–95th / 10th–90th).

---

## 7. LLM Integration: Meal Analysis from Photos and Text Descriptions *(Level A)*

The AI nutrition estimation stack splits generic LLM transport and safety mechanics (`:llm` — provider-agnostic `LlmClient`, structured-output JSON Schema enforcement, validation retries, call budget, and app-wide `DosingAdviceGuardrail`, backed by `:llm:openai-compat` using a BYO API key stored in Android Keystore, and designed so a lightweight backend proxy can later implement the same interface without changing UI or domain code) from the meal adapter (`:meal-ai` — `MealVisionAnalyzer`, meal prompts, meal schema, allowlist read-only nutrition tools, and `MealAnalysisCache`).

### 7.1. Input Modes *(Level A)*
The user can submit any of the following to the LLM:
1. **Photo only** (from camera or gallery); up to 3 photos of one meal, for example a plate, its package label, or what was left, go in one request in capture order ([D187](journal.md)). Nutrition label mode takes exactly one.
2. **Text description only** (e.g., *"bowl of borscht 350 g, slice of rye bread 40 g, and a spoon of sour cream"*).
3. **Combination: photo + text description/clarification** (e.g., plate photo + *"this is quinoa with chicken, 250 g, sugar-free sauce"* — text takes priority when resolving ambiguities such as hidden ingredients, cooking method, and portion weight).
4. **Nutrition label photo:** a photo of a package's nutrition table; the LLM reads the per-100 g values as printed into one component the user checks and completes with the weight eaten. It is offered next to barcode scanning (Section 3.2), for packages the barcode database does not know.

### 7.2. Response Format, Composite Meals, and Deterministic Math *(Level A)*
- LLM requests use strict **Structured Output (JSON Schema)** and break meals down into **components** wherever appropriate:
  - **Single/mixed dish** (e.g., *"borscht with beans and sour cream"*): evaluated as a single item with description and total macros.
  - **Composite meal** (e.g., breakfast: *fried eggs, bread, beans*): returned as an array of individual components, each with a name, natural unit (e.g., *egg*, *slice of bread*, *100 g of product*), unit count, and macros per unit (backed by the app's embedded defaults database or external APIs).
  - **Both in one meal** (e.g., *"soup with potato and cabbage with sour cream and two garlic buns"*): the mixed dish stays one component marked as a dish (unit *bowl*, its ingredients kept in its name), and separately countable items become their own components (*garlic bun × 2*). A dish is never split into ingredients; the next time, it is picked whole from past components.
  - Confidence level and brief notes/assumptions (e.g., *"assumed standard ~250 g portion, cooking oil included"*).
- **Calories (`kcal`) are never trusted directly from the LLM** — they are always recalculated deterministically in `:core:domain` via `carbs × 4 + protein × 4 + fat × 9`, and **automatically recalculated upon any manual edit to macros**, unit counts, or the portion slider.
- The language of LLM descriptions and notes matches the app's active locale.

### 7.3. Human-in-the-Loop, Request Persistence, and Iterative Refinement *(Level A)*
- **Persisting and caching requests in the DB:** every LLM request and response is saved in the local database (LLM request history cache). If the user accidentally closes the meal composer before saving, they can reopen and **select the last (or recent) request** without re-calling the API or spending extra tokens.
- An LLM response is **never saved as a meal automatically** — it opens as an editable draft form.
- The user can:
  - edit individual component quantities (e.g., change the number of eggs or slices of bread) or macros per unit for each component;
  - scale the entire portion up or down with the **slider** (proportionally recalculating macros and kcal);
  - add a text clarification and **re-request an updated estimate** (e.g., *"the portion is actually about half that size"*).

### 7.4. Safety, Privacy, and Resilience *(Level A)*
- **No medical advice:** the system prompt and response validation ensure the LLM estimates only food composition and macros and **never recommends insulin doses** or therapy adjustments.
- **Consent:** before the first LLM request the app asks for explicit consent that names the LLM provider the request goes to, and the user can withdraw it in Settings ([research 0002](research/0002-store-editions-mdr.md)).
- **Privacy:** only the photo and/or text of the current meal are transmitted; personal medical data, glucose history, and PII are never sent.
- **Resilience and cost control:** image resizing/compression before upload, timeouts, graceful fallback to manual entry when offline, token budget controls, and optional caching of repeated text queries.

---

## 8. Widget, Smartwatch Integration, and Localization *(Mixed: Levels A, B, F)*

### 8.1. Android Widget *(Mixed: Levels A, B)*
- A configurable home-screen widget is available on Android.
- **Displayed data:**
  - *(Level A)* compact **glucose chart for the last 4 hours**, **current glucose reading** in the app's global units (`mg/dL` or `mmol/L`), reading age, and trend/delta **only when provided by the source**;
  - *(Level B, `full` only)* target range / lower bound lines and app-computed trend/delta when not provided by the source.
- Tapping the widget opens the main chart screen in the app.
- The widget and the ongoing notification follow [UI spec 0015](specs/ui/0015-background-widget-and-notification.md); the notification shows the latest reading on the lock screen by default and a setting hides it there.

### 8.2. Local Server for Smartwatches (Xiaomi Amazfit / Zepp OS) *(Mixed: Levels A, B, F)*
- *(Level A)* The app can operate as an **on-device local HTTP server** (`127.0.0.1`, configurable port — e.g., ecosystem-compatible `17580` or a dedicated port) to deliver current data to smartwatches without requiring an external cloud server.
- **First target platform:** **Xiaomi Amazfit running Zepp OS** (via Zepp OS Side Service / watchface or a compatible bridge such as Watchdrip+).
- **Exposed data:**
  - *(Level A)* current glucose value, last reading timestamp, compact array of recent chart points, and trend/delta **only when provided by the source**;
  - *(Level B, `full` only)* app-computed trend/delta;
  - *(Level F, `full` only)* optionally active insulin (IOB) and forecast points.
- **API format:** compatibility with standard Nightscout/xDrip-style JSON (e.g., `/sgv.json`, `/status.json`) and/or a lightweight custom endpoint, simplifying integration with existing and custom Zepp OS watchfaces and future expansion to other watch platforms (Wear OS, Garmin, etc.).
- Documentation and settings note the requirement to exclude the app from aggressive Android battery optimization so the local background server stays reliable.
- **Timing (owner, 2026-12-19, D218):** the owner's watch reads the WatchDrip-style `/info.json` on `127.0.0.1:29863`, the same port where the local companion serves the events API that `ddiary` imports from; the server is built now, off by default, and never takes over a busy port: while the port is taken it retries once a minute and Settings shows "port busy", so turning it on is all that is left once `ddiary` is the primary source.
- **`/info.json` contract (D218):** `GET /info.json` (optional `graph=1`; optional long poll `newer_than=<utc ms>&wait=<s>`, at most 110 s), `text/plain` body with `status` (`now`, `isMgdl`, `bat`), `bg` (`val` in the display unit, `time`, `isStale` after 15 minutes, `delta`, `trend` as an xDrip trend name, `isHigh`, `isLow`, `tir`, `tirLow`, `tirHigh`, `hypoAlert`, `dim`), `treatment` (empty), `pump` (all `-1`), `external` (`time` 0) and with `graph=1` a `graph` of the last 3 hours (`lines` of `[utc ms, value]` points, `start`, `end`). *(Level A)* `delta`, `trend` and the range fields come only from the source (`trend` "NONE", `delta` "", flags false, `tir` "" otherwise) and the graph is one neutral line; *(Level B, `full`)* app-computed `delta`/`trend`, `isHigh`/`isLow` against the target range, 24-hour time in range, the graph split into high / in-range / low lines plus the target guides. *(Level F, `full`, later: T11.36, D219)* insulin on board (`predictIOB`), the forecast line and the watch hint (`predictBWP`, never an insulin dose). Never served: any write route such as `/add_treatments`.

### 8.3. Multilingual Localization *(Level A)*
- The app UI supports **localization in multiple languages** via standard string resource tables (e.g., English, Russian, and an extensible set of additional languages).
- Localization covers UI elements, notifications, widget, event category names, date/number formatting, and the language of LLM meal analysis responses.
- Language can follow the device system locale or be selected manually in Settings.

---

## 9. Editions (`store` and `full`)

The application is delivered in two editions — **`store`** (for distribution via Google Play / Apple App Store) and **`full`** (the complete edition with analytics, physiological modeling, forecasting, and direct CGM reading). Functionality is split into three levels — **A**, **B**, and **F**.

### 9.1. Level A — `store` Edition
Data ingestion, local storage, display, and manual logging only — **with no interpretation of glucose or insulin dose data**:
- glucose, insulin, and meal ingestion from the **local companion events API** and glucose ingestion from **Google Health Connect (`BloodGlucoseRecord`)**, **Nightscout**, and **xDrip+ broadcast** (display/storage only);
- manual diary for glucose, insulin, and meals; history; search; Home with the reading age and stat tiles including the 24-hour insulin total;
- **NFC smart pen** reading as a dose log;
- barcode scanning (Open Food Facts and others);
- LLM macro estimation for meals (Human-in-the-Loop);
- basal insulin reminder;
- physical activity tracking and display;
- Android widget and smartwatch sync showing the current glucose value.

### 9.2. Level B — `full` Only *(keep a build-time switch for Level B for future flexibility — never a runtime flag)*
Analytics, range interpretation, and threshold notifications:
- **TIR / TBR / GMI** and **AGP** (see Section 6.9);
- target range lines on the chart and widget;
- delta and trend when computed by the app rather than provided by the source;
- threshold alerts and the "no glucose data for N minutes" alert (default 20 min, configurable 15–60 min, cannot be turned off, [D330](journal.md); moving it to Level A depends on [Research 0002](research/0002-store-editions-mdr.md)).

### 9.3. Level F — `full` Only
Direct sensor communication, calibration, and physiological modeling:
- direct **FreeStyle Libre 2** (and other CGM) reading;
- sensor calibration via glucometer;
- unexplained rise detector (30 min);
- personal insulin timings, **ISF**, **$K_{\text{carb}}$**;
- glucose forecast (3–4 h with confidence band), **IOB / COB**, **"What-if"** simulator;
- predictive hypoglycemia alerts.

### 9.4. Separation Mechanism — Gradle Modules
- Edition separation is enforced through **Gradle module structure**, not conditional UI hiding inside a single binary.
- The `:app-store` module has **zero dependencies on Level B or Level F modules**; this architectural boundary will be enforced by a planned automated **fitness check** in CI/build verification once the modules exist.
- Runtime flags (`FeatureCapabilities`) are **never used** to disable features in the `store` edition — they are reserved strictly for user-configurable settings inside `full`.

### 9.5. Planned Modules
- **Level A:** `:core:common`, `:core:domain`, `:core:data`, `:ingest:local-events`, `:ingest:healthconnect`, `:ingest:nightscout`, `:ingest:xdrip`, `:diary`, `:llm`, `:llm:openai-compat` *(planned rename of `:meal-ai:openai-compat`)*, `:meal-ai`, plus Level A Android adapter modules (see [docs/architecture.md](architecture.md))
- **Level B:** `:insights`
- **Level F:** `:data-f`, `:model`, `:forecast`, `:cgm-direct`, `:calibration`
- **App entrypoints:**
  - `:app-store` depends **only** on Level A modules;
  - `:app-full` depends on all modules (Levels A + B + F).

### 9.6. `store` Edition Autonomy
- The architecture and dependency graph of Level A modules must allow **extracting the `store` edition into a separate repository** if needed, without carrying over Level B or Level F code.

---

## 10. Open Questions for the Next Iteration

1. **Criteria for "relatively flat" glucose (insulin onset) and "steady rise" (30 min):**
   - Numeric thresholds for flat glucose before an injection (e.g., $|\Delta BG| \le 0.1\text{ mmol/L}$ per 5 min over 15–30 min).
   - Numeric thresholds for the 30-minute unexplained rise detector (e.g., total rise $\ge 1.5\text{–}2.0\text{ mmol/L}$ with positive slope across most 5-minute intervals and no active meal).
2. **Sensor calibration details:** resolved — a fading meter offset instead of WLS, with its bounds, rate guard and rewrite window in the [`:calibration` module spec](specs/0010-calibration.md) ([D210](journal.md), [D211](journal.md)).
3. **Hypoglycemia risk notification behavior:** resolved for the Level B low, high and no-data alerts — repeat every 5 minutes until acknowledged, then once per episode (low re-alerts after 20 minutes still below, settable; high once, optional first-alert delay), re-arm after 15 minutes back in range, opt-in Do Not Disturb override for low and no data ([research 0012](research/0012-glucose-alerts-and-forecast-behaviour.md), [D323](journal.md)); owner decisions [D328](journal.md) as revised by [D330](journal.md) (as in diapilot): the low and high alerts can be turned off, the no-data alert cannot; no global silence, only a pause after a carb logged during a low; a low lasting 25 minutes escalates; vibration only as a sound setting; the full alert on the lock screen; and the predictive low alert is settled with research 0012 Part B.
4. **Excluding "dirty" days from the ISF rolling window and minimum sample size for insulin timings:**
   - Behavior when a meal/bolus occurs near 04:00 or CGM data has gaps.
   - Minimum number of valid episodes required to switch from manufacturer timings to personally calculated timings.
5. **Technical defaults and contracts:**
   - Time window for automatic "Air shot" detection during NFC pen reads: resolved — at most 2 U before a larger dose of the same pen within 2 minutes by default, settable (Section 3.1.3, [D200](journal.md)).
   - Population-average defaults for gastric emptying rate (kcal/hour), "carb sieve", and how the forecast confidence band width is calculated.
   - Exact JSON contract for the local watch server (Zepp OS) and JSON Schema for `MealVisionAnalyzer` responses.
6. **Physical activity on the chart (Google Health Connect):**
   - Which primary metric is plotted as the main activity line on the chart (heart rate, intensity/steps per minute, or a switchable layer) and on what scale?
7. **Forecast curve inertia:**
   - Limits on how fast the forecast slope may change, transition duration, and how the observed CGM trend is weighted against the physiological model over time; to be settled by a dedicated research.
8. **Injection site modeling:**
   - Per-site insulin timing and ISF differences, minimum episodes per site before leaving the all-sites fallback, and how lipodystrophy zones are handled; to be settled by research.
9. **Deleting imported records:** resolved — a local deletion marker by source and external ID keeps a user-deleted imported record from returning; only Undo restores it (Section 4.3, [D135](journal.md)).
10. **Meal duration and texture in the model:**
   - Whether and how the Level F model uses meal duration and component texture (for example a slower or faster absorption profile) needs research or backtesting before it leaves `hypothesis`; until then the fields are recorded only. Research [0011](research/0011-meal-absorption-for-the-forecast.md) supports faster liquids and a lag for solids but not their size for the owner's meals; the backtest (T09.1) decides.
11. **Manual activity records:**
   - Which fields a manual activity record holds (type, duration, intensity) and how activity could adjust ISF in the Level F model; the composer keeps the Activity tab reserved until this is decided.
