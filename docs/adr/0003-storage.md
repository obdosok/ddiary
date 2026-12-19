# ADR 0003: Local-First Storage with SQLDelight and Separate Databases per Level

## Status
Accepted (2026-12-09)

## Based on research
- [Research 0001: Local Storage — Room KMP vs. SQLDelight (R5)](../research/0001-storage-sqldelight.md)

## Context
`ddiary` is local-first with unlimited glucose history retention, time-series queries (3-day chart windows, 7-day paginated history, AGP percentiles, daily ISF rollups), and strict isolation between Level A (`store`) and Level F (`full`) data. Calibration points, raw sensor values, and model parameter snapshots must never leak into Level A storage. See [docs/architecture.md](../architecture.md) Section 4 for the storage principles.

## Decision
- Use **SQLDelight** on SQLite as the local persistence layer.
- Maintain **separate SQLite database files per level**:
  - Level A database owned by `:core:data` (diary readings, injections, meal components, food defaults, LLM request cache, activity, settings, outbox).
  - Level F database owned by `:data-f` (sensor sessions, calibration points, unexplained rise events, model parameter snapshots).
- Level F modules (`:model`, `:calibration`, `:forecast`) depend on `:data-f` and read Level A data exclusively through `:core:data` repositories. Backup/export includes both database files in `full`.

## Consequences
- **Positive:** Level A and `:app-store` contain zero Level F calibration or modeling tables; SQL-first queries fit time-series windowing and aggregations cleanly and run fast on in-memory JVM SQLite without code-generation annotation processors.
- **Negative:** Cross-level queries cannot use SQL joins and must compose through repositories; backup and restore in `full` must coordinate two database files.
- *Amendment (2026-12-13, owner-approved):* the Level A KMP storage adapter targets Android through the Android-KMP library plugin (`com.android.kotlin.multiplatform.library`) and keeps the SQLite driver factory in `androidMain` only; the [architecture 2.2](../architecture.md#22-module-catalog-kmp-vs-android) catalog stays `KMP` and the [library placement rule](../architecture.md#library-placement-rules) allows `android.*` in `androidMain` source sets (currently `:core:data` and `:data-f` have one; T03.13, T08.2).

## Rejected Alternatives
- **One combined database:** Leaks Level F calibration and modeling tables into `:core:data` and `:app-store`, undermining Level A autonomy and clean extraction of the `store` edition.
- **Room:** Requires KSP code generation; Room 3 is a very recent major version and AI agents easily mix up Room 2 and Room 3 APIs; SQL-first queries in SQLDelight are a better fit for time-series analytics.
