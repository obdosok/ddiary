# Research 0002: Store Editions & EU MDR / App Store Boundaries *(R6)*

## Question
Which `ddiary` features can ship in the `store` edition (Google Play / Apple App Store) without medical-device (MDSW) registration under EU MDR and store policies, and how should the `store` vs. `full` boundary be structured?

## Date
2026-12-08

## Sources
- Internal regulatory report on diabetes apps, app stores, and EU MDR (referencing EU Borderline Manual v5, April 2026; Apple medical-device declarations effective 2026-03-26; MDCG 2019-11 rev.1; and proposed MDR reform COM(2025) 1023).
- [docs/spec.md](../spec.md)

## Findings

### Core Regulatory Criterion
The regulatory line is **not** whether a feature predicts the future; it is whether a feature **does anything with glucose or insulin-dose data beyond transmission, storage, and display**. Any interpretation (percentages, color-coded zones, thresholds, computed slope/trend, anomaly detection) qualifies as EU MDSW Class >= IIa.

**MDCG Rule 3.5:** Without architectural separation into distinct modules, the entire application inherits the risk class of its highest-risk module. A single TIR calculation inside the store build is enough to classify the entire build as Class IIa.

### Edition Levels
- **Level A — defensible without registration (EU and US):** data transmission, storage, display, and manual diary logging.
- **Level B — tolerated in practice by stores (e.g., Gluroo, GlucoDataHandler), but EU MDSW Class IIa by law:** publishing requires declaring "not a medical device" in Apple/Google declarations contrary to MDCG guidance; Google Health Connect also restricts use of its data in products that may qualify as medical devices.
- **Level F — `full` / OSS only:** Class IIb and above, plus intellectual-property and GPL licensing risks.

### Feature Classification (Spec Alignment)

| Feature (Spec Section) | Level | Notes |
| :--- | :--- | :--- |
| Health Connect, Nightscout, xDrip+ broadcast — ingestion and display only (2.1) | A | Hard to justify `connectedDevice` FGS for a broadcast listener; no broadcast on iOS |
| Direct FreeStyle Libre 2 NFC/BLE reading (2.1) | F | Rule 3.3 -> >= IIb, Art. 16, Abbott DMCA precedent, third-party GPL code |
| Glucometer sensor calibration (2.4) | F | Modifies primary values of a Class IIb measurement chain |
| Raw glucose chart, pinch-zoom, event icons (2.3) | A | No color-coded "normal / danger" zones |
| Target range line on chart and widget (2.3, 8.1) | **B** | Colored/bounded range implies clinical interpretation |
| 5-minute delta and trend arrow (2.3) | A if provided by source; **B** if app-computed | Computing slope is interpretation; pass through source-provided direction/delta in Level A |
| Manual diary: glucose, insulin, meals, composite dishes, history, search, repeat, time shifts (3, 4) | A | |
| NFC smart pens as a dose log (3.1.2) | A (with risk caveat) | Acceptable while doses never feed into IOB or dosing calculations |
| "Air shot" flag, manual and auto (3.1.3) | A | Data hygiene; in `store` it feeds no calculations |
| Basal insulin reminder button (3.1.4) | A | User-configured schedule reminder |
| Home stat tiles: last dose, last meal, 24-hour insulin total (2.5) | A | Plain sums and ages of logged records; no assessment ([D118](../journal.md)) |
| Reading age and stale or "—" header after 15 min / 1 h (2.3) | A | Passive age display; distinct from the "No glucose data" alert below |
| Barcode scanning / Open Food Facts (3.2) | A | |
| LLM macro estimation (7) | A | Provided grams never feed into dose calculations; requires explicit user consent naming the LLM provider (Apple 5.1.2(i)) |
| Unexplained-rise detector (3.4) | F | Curve-shape detection (IIa), and prompting "missed bolus?" (IIb) |
| Physical activity from Health Connect (3.5) | A | Wellness data |
| TIR, TBR, GMI, AGP (6.9) | **B** | Textbook MDCG "trend analysis" (mySugr Logbook = IIa); legal in the US |
| Personal insulin timings, ISF, $K_{\text{carb}}$ (6.2–6.4) | F | IIa–IIb; dosing parameter estimation |
| 3–4 h forecast, IOB/COB (6.6) | F | IIb |
| What-if simulator (6.6) | F | IIb (arguably III) |
| Predictive hypoglycemia alerts (6.7) | F | IIb |
| Threshold alerts on current glucose (5.1) | B (legally closer to F) | MDCG treats alarms as medical device functionality; US requires PJT registration |
| "No glucose data for N minutes" alert | Candidate A (currently **B** in spec) | Safest operational alert for `store`; kept in Level B until confirmed |
| Widget and local watch server with current value (8.1, 8.2) | A | Inherits risk class of displayed data; forecast and IOB on watch are `full`-only |
| Backup and export | A | On iOS, health data must not be stored in iCloud |

### Recommended Store Scope & Structural Requirements
- **`store` = Level A only.** Level B (TIR/AGP, target range lines, app-computed delta/trend, threshold alerts) ships in `full` only, behind a build-time switch for future flexibility (e.g., after legal review or EU MDR reform COM(2025) 1023, not expected before 2028).
- **Physical Gradle module boundary:** Level B and Level F code live in separate Gradle modules; `:app-store` and all Level A modules must have zero direct or transitive dependencies on Level B or Level F, enforced by automated CI fitness checks (and later APK class checks).
- **Distinct distribution identity:** `full` / OSS must use a different app name, different `applicationId`, and separate documentation; the `store` listing must not link to `full`. This supports extracting `store` into its own repository if needed.
- **Licensing & IP hygiene:** The Level A core must remain cleanly owned (external contributions require a CLA); GPL code from xDrip+ or Juggluco must never enter shared Level A modules. Repository license choice remains an open owner decision.
- **Store operational requirements:** Google Play requires a closed test (12 testers for 14 days), Health apps declaration, foreground-service justification video, and Data safety disclosure for sending meal/health info to an LLM provider. Apple requires a medical-device declaration and EU DSA trader status.

## Confidence and caveats
- **Legal review required before expanding beyond Level A:** If Level B features are ever considered for `store`, consult a regulatory lawyer on EU qualification of TIR/AGP, Class IIa vs. IIb classification of alerts/alarms, accuracy of the "not a medical device" declaration, and whether open-source distribution constitutes commercial activity under MDR.
- **"No glucose data for N minutes" alert:** Although this research identifies it as a candidate for Level A, `docs/spec.md` keeps it in Level B (`full` only) for now until the store/MDR position is finalized.
- **Regulatory evolution:** EU MDR reform (COM(2025) 1023) is not expected to take effect before 2028; store policies (Apple/Google) can tighten independently at any time.

## Used by
- [ADR 0002: Store and Full Editions via Gradle Modules](../adr/0002-store-and-full-editions.md)
- [docs/spec.md Section 5.1](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b)
- [docs/spec.md Section 9](../spec.md#9-editions-store-and-full)
- [docs/architecture.md Section 2](../architecture.md#2-module-structure-and-dependency-rules)
