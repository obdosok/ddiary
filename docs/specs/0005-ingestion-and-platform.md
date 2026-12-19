# Module Spec: Level A Ingestion & Platform Adapters (`:ingest:*`, `:platform:*`)

Level A adapter modules implementing `:core:domain` ports (`PullSource`, `PushSource`) and the `:core:common` `SecureSecretStore` and routing all ingested data through `:diary`'s entry services. See [docs/spec.md Sections 2.1, 3.1.2, 3.5 & 5.3](../spec.md#21-glucose-data-sources-mixed-levels-a-f), [docs/architecture.md Sections 2.2 & 3.3](../architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path), [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md), [local-events-api-v1.md](local-events-api-v1.md), and [docs/security/threat-model.md](../security/threat-model.md).

## Why
- Isolate third-party protocols and Android system APIs behind `:core:domain` ports so core storage, diary, and future iOS adapters remain unaffected by platform or vendor changes.
- Enforce strict boundary validation on untrusted external payloads (Nightscout HTTP JSON, xDrip+ Android broadcasts, NFC tags) before data enters `:diary`.
- Protect BYO LLM API keys and integration tokens exclusively in Android Keystore.

## Modules & Responsibilities

### 1. `:ingest:local-events` (Level A, **KMP**)
- Implements `PullSource` over the read-only loopback companion events API (`GET http://127.0.0.1:29863/api/v1/events?after=<seq>&limit=500`, [local-events-api-v1.md](local-events-api-v1.md), [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md)) using the owner-approved Ktor HTTP client and `kotlinx-serialization` ([journal D52](../journal.md)).
- **Pagination & cursor persistence:** loops immediately while `has_more == true`, persisting `next_after` and the pinned `source_id` in `:core:data`'s `sync_cursor` table. The adapter cursor carries `after` and a non-blank `pinnedSourceId`; only a `null` cursor is unpinned (`after=0`), and the first successful page pins the returned `source_id`.
- **Source pinning & error handling:**
  - Pins `source_id` on the first successful sync. If `source_id` changes on a later sync, **stops syncing immediately** and surfaces a `"new source installation"` state requiring explicit user confirmation before resetting the cursor to `0` and importing (never resets silently).
  - Because HTTP `410` error bodies do not include `source_id`, on `410` the adapter probes `after=0` and verifies `response.source_id == pinned_source_id` **before** resetting the persisted cursor or writing any events: if `source_id` matches, it restarts automatically from `after=0` (idempotent via `(source, external_id)` and `higher revision wins`); if `source_id` differs, it halts and surfaces `"new source installation"` without mutating cursor state.
  - On `400`, `500`, `503`, unreachable endpoint, or malformed JSON/envelope (not JSON, wrong `version`, missing `source_id`/`next_after`/`has_more`/`events`), returns a typed `DomainError`, never mutates the persisted cursor or pinned `source_id`, and never fabricates `glucose = 0`.
  - A problem in one event never fails the page: unknown `type` or insulin `kind`, missing or invalid per-type fields, bad or out-of-tolerance timestamps, unknown glucose unit, non-finite converted glucose, negative meal grams, and `revision < 1` skip that event and are counted in `PullBatch.skipped` so the page and cursor survive (values are never logged).
- **Provenance & revisions:** tags every event with `SourceId.LOCAL_COMPANION`, `externalId = event.id`, and `sourceRevision = event.revision`. Revisions (`higher revision wins`) and deletions (`deleted: true` -> soft delete) are applied through `:diary`'s entry services.
- **Glucose:** reads `unit` (`mmol/L` or `mg/dL`, never assumes), converts to canonical `mg/dL` without extra rounding, and preserves the per-channel `sourceChannel` (`libre_ble`, `xdrip_sgv`, `xdrip_broadcast`, `libre_nfc`, `xdrip_import`).
- **Insulin:** maps `kind` (`bolus` -> `BOLUS`, `basal` -> `BASAL`, `prime` -> `PRIME`). Stores `prime` records with `category = PRIME` and `is_air_shot = true`; all downstream calculations exclude priming shots solely by `is_air_shot` (`PRIME` is informational).
- **Meals:** stores verbatim `text`, optional `carbs_g` together with `carbs_source` (`manual | preset | llm | anchor` or absent — never fabricates `0 g`; a `carbs_source` without `carbs_g` maps to null and an unknown code becomes null while keeping the grams), optional whole-meal `protein_g`/`fat_g` from [D147](../journal.md) (absent -> null, never parsed from `analysis`; no kcal; negative grams skip the event), and optional `analysis` as opaque text (`null` when absent vs `""` when empty; never treated as a structured contract).
- **Timestamps & ordering:** API timestamps are UTC without offset. Fills `EventTime.utcOffsetSeconds` via `:core:common`'s separate `LocalOffsetResolver` port (not a method on `Clock`), backed on Android by the device timezone's historical offset at `occurred_at` and by a deterministic fake in JVM tests. Orders time series by `occurred_at` (`seq` is cursor-only) and allows a 60 s tolerance for `occurred_at` ahead of `received_at` (the contract's `libre_ble` rounding is up to 30 s ahead by design; the 60 s is the tolerance).
- **Sync trigger & Android network config:** `EP03` triggers sync on app resume and manual refresh (background polling policy remains open in `T02.19` / [architecture 7.2](../architecture.md#7-open-questions)). `:app-store` (and `:app-full`) allow cleartext HTTP **only** for `127.0.0.1` and `::1` via Android Network Security Config (`cleartextTrafficPermitted="false"` globally).
- **App composition roots:** each app owns its wiring (D121): it builds the Ktor Android `HttpClient`, the `LocalEventsSource`, its `LocalEventsCursor` codec, and the `SyncSourceUseCase` over `:diary`'s ingestion router and cursor store with an application-wide scope; an activity-lifecycle trigger launches one sync with a fresh `TraceId` when the app comes to the foreground (temporary EP03 trigger, replaced by the background scheduler in T11.29).
- **Tests:** JVM contract tests using `ktor-client-mock` against the examples in [local-events-api-v1.md](local-events-api-v1.md), including glucose/insulin/meal mapping (reported protein/fat too), revisions & deletions, `prime` -> `is_air_shot = true`, absent vs empty `analysis`, `occurred_at` up to 60 s ahead of `received_at`, every per-event skip cause with the page and cursor surviving and `skipped` counted, `source_id` mismatch halting sync for explicit user confirmation, and HTTP `410` with matching `source_id` restarting from `after=0`.

### 2. `:ingest:nightscout` (Level A, **KMP**)
- Implements `PullSource<NightscoutCursor>` emitting `GlucoseSourceEvent`s using Ktor HTTP client over TLS (never weakens TLS certificate or hostname verification).
- Parses Nightscout `/api/v1/entries.json` payloads strictly at the boundary: handles malformed JSON, missing fields, non-finite numbers, and unexpected units without crashing; preserves `SourceId.NIGHTSCOUT` and `externalId` (entry `_id`) plus source-provided delta/trend when present.
- Reads optional API secret/token strictly from `SecureSecretStore`; never logs tokens or glucose values.
- Tested on JVM with mocked Ktor engine and malformed/adversarial payload fixtures.

### 3. `:ingest:healthconnect` (Level A, **Android**)
- Implements `PullSource` adapters for Google Health Connect:
  - **Glucose (`BloodGlucoseRecord`):** primary glucose source for `store` edition ([spec 2.1](../spec.md#21-glucose-data-sources-mixed-levels-a-f)), mapping `metadata.id` to `externalId` with `SourceId.HEALTH_CONNECT` and preserving original zone offset.
  - **Physical activity:** reads activity records (heart rate, steps, exercise sessions) for the chart activity line ([spec 3.5](../spec.md#35-physical-activity-level-a)); primary plotted metric is open ([spec Section 10.6](../spec.md#10-open-questions-for-the-next-iteration)).
- Handles Health Connect availability/permission errors via typed `DomainError` results without crashing.

### 4. `:ingest:xdrip` (Level A, **Android**)
- Implements `PushSource` over Android xDrip+ broadcast intents (`com.eveningoutpost.dexdrip.BgEstimate` / compatible action).
- Validates intent extras strictly as untrusted IPC input (finite glucose value, valid timestamp, optional source delta/trend); tags `SourceId.XDRIP` and deterministic `externalId`.

### 5. `:platform:nfc-pen` (Level A, **Android**)
- A tap reader, not a `PushSource` ([ADR 0009](../adr/0009-nfc-smart-pen-reading.md)): `PenTagReader.canRead(tag)` is true for tags offering `IsoDep`; `read(tag): PenReadResult` runs one bounded session off the main thread and returns `Read(PenScan)` or `TagLost`, `NotAPen`, `Unsupported`, `Malformed`.
- **Protocol (NovoPen 6 / Echo Plus, clean implementation from [research 0007](../research/0007-novopen-nfc-protocol-and-licensing.md)):** NFC Forum Type 4 tag selection (NDEF application, capability container for the maximum read and write sizes, NDEF file), PHDC `PHD` record framing with the sequence nibble and acknowledgements, IEEE 11073-20601 association, configuration accept, attribute GET (model, serial, relative time), PM-store segment info, segment data transfer, and release.
- **Layers:** pure Kotlin codecs and a manager state machine (bytes in, actions out; no Android types; unit-tested with synthetic vectors), plus a thin `IsoDep` transport (selection, chunked reads and writes, timeouts).
- **Bounds:** at most 200 turns, 16 segments and 1,000 entries per session; entries with an invalid flag word, the units sentinel, units outside `(0, 60]`, or a mapped instant later than the scan time or older than 12 months are dropped; any length or structure mismatch ends the session as `Malformed`. Instants: `scanTime − (penRelativeNow − entryRelative)` seconds.
- **Output:** `PenScan(model, serial, readings: List<PenDoseReading>)` with `PenDoseReading(relativeSeconds, units, eventTime)` from `:core:domain`; logs only event codes (`nfcpen.read_failed`, …) through `Logger`, never serials or doses. Additional pen models implement `PenTagReader` behind the same result type.

### 6. `:platform:keystore` (Level A, **Android**)
- Implements `SecureSecretStore` (`:core:common`) with an AES-256-GCM key in the Android Keystore (platform APIs, no AndroidX Security, [D57](../journal.md)); one blob per `SecretName` (version byte, IV length byte, IV, ciphertext including the GCM tag) in `noBackupFilesDir`, written atomically.
- Stores and retrieves `ApiKey` secrets: BYO LLM keys and integration tokens (today `SecretName` has only the LLM key slot; new slots come with their features); never writes plaintext secrets to `SharedPreferences`, SQLite, or logs. Failures come back as `SecretStoreResult`; a blob that no longer decrypts (including a Keystore `ProviderException`) is deleted, logged once as `keystore.secret_unreadable`, and read as `null`.

### 7. `:platform:logging` (Level A, **Android**)
- Implements the `:core:common` `Logger` port as rotating private-storage log files — never SQLite, never an external crash service, excluded from device and cloud backup — with 14-day/5 MB retention, repeat aggregation by `(eventCode, error.typeName)`, and an uncaught-crash handler through the same redaction path ([ADR 0008](../adr/0008-error-logging-foundation.md)).
- Wired in `:app-store` by [T06.10](../tasks/C06/T06.10-platform-file-logger-adapter-and-retention.md) and in `:app-full` by [T11.12](../tasks/C11/T11.12-app-full-scaffold-and-level-b-wiring.md); records never contain health values, tokens, or free-text messages.
- The system `Clock`/`IdGenerator` implementations are not owned by this module: `:app-store` owns them for [T11.8](../tasks/C11/T11.8-wire-ep01-manual-glucose-slice.md) and passes them to `Logging.create(context, clock, idGenerator)`; [T11.12](../tasks/C11/T11.12-app-full-scaffold-and-level-b-wiring.md) decides whether `:app-full` extracts a shared module.

## Constraints
- All modules are **Level A**: zero dependencies on Level B (`:insights`) or Level F (`:data-f`, `:calibration`, `:model`, `:forecast`, `:cgm-direct`).
- Adapters **never write directly to SQLite**; all readings pass through `:diary`'s entry services (`raw -> plausibility -> dedup -> write`).
- Zero logging of health data, raw payloads, or secrets.
- Every new external dependency (Ktor, `kotlinx-serialization`, Health Connect SDK, AndroidX Security/NFC) requires explicit owner approval before implementation.

## Out of Scope
- Direct BLE/NFC CGM sensor communication (`:cgm-direct`, Level F, C11).
- Android background scheduling (`WorkManager` / `ForegroundService`, open in [architecture 7.2](../architecture.md#7-open-questions), C11).
- Home-screen widget (`:platform:widget`) and loopback watch server (`:platform:watch-server`), C11.
