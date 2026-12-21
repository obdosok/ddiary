# Research Notes

Structured technical and regulatory research supporting architectural decisions (`docs/adr/`) and specification updates (`docs/spec.md`).

## Convention

- **Independent first ([D225](../journal.md)):** research a domain question from primary sources (and the owner's data where allowed) before looking at another implementation such as diapilot; that one goes into `## Findings` only as a comparison.
- **One file per research:** `NNNN-topic.md` (zero-padded sequential ID, lowercase kebab-case topic).
- **Required sections:**
  - `## Question` — the specific question or trade-off investigated.
  - `## Date` — ISO date (`YYYY-MM-DD`) when the research was conducted.
  - `## Sources` — links to primary documentation, regulations, or reports.
  - `## Findings` — concise comparison, evidence, and recommendation.
  - `## Confidence and caveats` — uncertainties, assumptions, expiration risks, or legal/technical follow-ups.
  - `## Used by` — links to ADRs or spec sections that rely on this research.

## Index

- [0001-storage-sqldelight.md](0001-storage-sqldelight.md) *(legacy ID: R5)* — Room KMP vs. SQLDelight 2.x for local persistence.
- [0002-store-editions-mdr.md](0002-store-editions-mdr.md) *(legacy ID: R6)* — Store edition boundaries under EU MDR and App Store / Google Play policies.
- [0003-agent-context-economy-and-mcp.md](0003-agent-context-economy-and-mcp.md) — Developer-agent context economy, an A/B/C experiment, and where MCP fits.
- [0004-semantic-meal-search.md](0004-semantic-meal-search.md) — On-device multilingual semantic search over meals and foods, hybrid with lexical search.
- [0005-decision-models-meal-pre-check.md](0005-decision-models-meal-pre-check.md) — Decision-only models (System 1) as a cheap pre-check and dual-LLM layer before the meal estimate.
- [0006-libre2-direct-reading-feasibility.md](0006-libre2-direct-reading-feasibility.md) — FreeStyle Libre 2 direct NFC/BLE reading: feasibility, IP and licensing, coexistence, variants, owner options.
- [0007-novopen-nfc-protocol-and-licensing.md](0007-novopen-nfc-protocol-and-licensing.md) — NovoPen 6 / Echo Plus NFC reading: protocol, priming, licensing and reuse options, Android NFC, store policy.
- [0008-libre2-meter-calibration-backtest.md](0008-libre2-meter-calibration-backtest.md) — Libre 2 meter calibration methods backtested on the owner's data: factory OOP2 values vs MeterCal, xDrip+ and decaying offsets; history rewrite; why the companion's calibration diverged.
- [0009-personal-insulin-action-timing.md](0009-personal-insulin-action-timing.md) — Personal insulin action timing: phases on the glucose-effect curve, a label-based default curve per insulin, an experimental personal curve fit, the steepest-fall heuristic as a cross-check; owner data and diapilot compared.
- [0010-isf-carb-factor-iob-cob.md](0010-isf-carb-factor-iob-cob.md) — ISF, carbohydrate impact factor, IOB and COB: apparent $K_{\text{carb}}$ prior, correction-episode ISF with dirty-day rules, the daily balance as a consistency check, bolus-only IOB, Hovorka gut model for COB.
- [0011-meal-absorption-for-the-forecast.md](0011-meal-absorption-for-the-forecast.md) — Meal absorption for the forecast rise: carbohydrate timing classes, fat and protein, the kcal queue and carb sieve, texture and duration, no glycaemic index from the LLM; primary sources, the owner's data, diapilot as comparison.
- [0012-glucose-alerts-and-forecast-behaviour.md](0012-glucose-alerts-and-forecast-behaviour.md) — Glucose alert repeat, re-arm and Do Not Disturb behaviour from consensus, manufacturer and Android sources (Part A); forecast inertia, band and predictive low (Part B, pending).
- [0013-physical-activity-metric-and-insulin-sensitivity.md](0013-physical-activity-metric-and-insulin-sensitivity.md) — Physical activity: the chart activity line and its scale, manual activity record fields, and how activity changes insulin sensitivity in T1D (owner observation D388, owner data, diapilot as comparison).
- [0014-glycemic-metrics-and-agp.md](0014-glycemic-metrics-and-agp.md) — TIR/TBR/TAR/GMI and AGP definitions, data sufficiency, 1-minute and 15-minute data and gaps; owner-data check.

## Evidence Levels for Domain Claims

Every physiological or glucose-impact claim in `docs/spec.md`, `docs/specs/`, `docs/adr/`, and `[domain]`/`[forecast]`/`[insulin]` entries in `docs/journal.md` must carry one of three explicit evidence levels:

- **`research`** — supported by a link to a note in `docs/research/` or a primary external clinical/scientific source.
- **`observation`** — the owner's personal dated observation (`YYYY-MM-DD`). **Only the owner records observations.**
- **`hypothesis`** — unverified hypothesis. A hypothesis may be implemented **only** as an optional/experimental element validated by backtesting or research; it **never** becomes a default model parameter.

**Rules for agents:**
- Never add a physiological or glucose-impact claim without an evidence level.
- Never upgrade an evidence level (e.g., from `hypothesis` to `observation` or `research`) without owner approval and cited evidence.
