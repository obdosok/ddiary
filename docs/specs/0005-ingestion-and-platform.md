# Module Spec: Level A Ingestion & Platform Adapters (`:ingest:*`, `:platform:*`)

Level A adapter modules implementing `:core:domain` ports (`PullSource`, `PushSource`, `SecureSecretStore`) and routing all ingested data through `:core:data`'s single write path. See [docs/spec.md Sections 2.1, 3.1.2, 3.5 & 5.3](../spec.md#21-glucose-data-sources-mixed-levels-a-f), [docs/architecture.md Sections 2.2 & 3.3](../architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path), and [docs/security/threat-model.md](../security/threat-model.md).

## Why
- Isolate third-party protocols and Android system APIs behind `:core:domain` ports so core storage, diary, and future iOS adapters remain unaffected by platform or vendor changes.
- Enforce strict boundary validation on untrusted external payloads (Nightscout HTTP JSON, xDrip+ Android broadcasts, NFC tags) before data enters `:core:data`.
- Protect BYO LLM API keys and integration tokens exclusively in Android Keystore.

## Modules & Responsibilities

### 1. `:ingest:nightscout` (Level A, **KMP**)
- Implements `PullSource<RawGlucoseReading, NightscoutCursor>` using Ktor HTTP client over TLS (never weakens TLS certificate or hostname verification).
- Parses Nightscout `/api/v1/entries.json` payloads strictly at the boundary: handles malformed JSON, missing fields, non-finite numbers, and unexpected units without crashing; preserves `SourceId.NIGHTSCOUT` and `externalId` (entry `_id`) plus source-provided delta/trend when present.
- Reads optional API secret/token strictly from `SecureSecretStore`; never logs tokens or glucose values.
- Tested on JVM with mocked Ktor engine and malformed/adversarial payload fixtures.

### 2. `:ingest:healthconnect` (Level A, **Android**)
- Implements `PullSource` adapters for Google Health Connect:
  - **Glucose (`BloodGlucoseRecord`):** primary glucose source for `store` edition ([spec 2.1](../spec.md#21-glucose-data-sources-mixed-levels-a-f)), mapping `metadata.id` to `externalId` with `SourceId.HEALTH_CONNECT` and preserving original zone offset.
  - **Physical activity:** reads activity records (heart rate, steps, exercise sessions) for the chart activity line ([spec 3.5](../spec.md#35-physical-activity-level-a)); primary plotted metric is open ([spec Section 10.6](../spec.md#10-open-questions-for-the-next-iteration)).
- Handles Health Connect availability/permission errors via typed `DomainError` results without crashing.

### 3. `:ingest:xdrip` (Level A, **Android**)
- Implements `PushSource` over Android xDrip+ broadcast intents (`com.eveningoutpost.dexdrip.BgEstimate` / compatible action).
- Validates intent extras strictly as untrusted IPC input (finite glucose value, valid timestamp, optional source delta/trend); tags `SourceId.XDRIP` and deterministic `externalId`.

### 4. `:platform:nfc-pen` (Level A, **Android**)
- Implements `PushSource` for Android NFC smart insulin pens (initial target: NovoPen 6 / NovoPen Echo Plus) behind a pen-protocol abstraction so additional pen models can be added without modifying `:diary` or `:core:data`.
- Emits parsed pen dose records via `PushSource` with `SourceId.NFC_PEN` and deterministic `externalId` (pen identifier + timestamp + dose), to be wired in `:app-store` into `:diary`'s `ImportNfcInsulinUseCase` (`T04.2`), which applies the optional default `InjectionSite` and deduplication.

### 5. `:platform:keystore` (Level A, **Android**)
- Implements `SecureSecretStore` (`:core:domain`) backed by Android Keystore (AES-GCM key wrapping).
- Stores and retrieves `ApiKey` (BYO LLM keys) and integration tokens securely; never writes plaintext secrets to `SharedPreferences`, SQLite, or logs.

## Constraints
- All modules are **Level A**: zero dependencies on Level B (`:insights`) or Level F (`:data-f`, `:calibration`, `:model`, `:forecast`, `:cgm-direct`).
- Adapters **never write directly to SQLite**; all readings pass through `:core:data`'s single write path (`raw -> plausibility -> dedup -> write`).
- Zero logging of health data, raw payloads, or secrets.
- Every new external dependency (Ktor, `kotlinx-serialization`, Health Connect SDK, AndroidX Security/NFC) requires explicit owner approval before implementation.

## Out of Scope
- Direct BLE/NFC CGM sensor communication (`:cgm-direct`, Level F, E11).
- Android background scheduling (`WorkManager` / `ForegroundService`, open in [architecture 7.2](../architecture.md#7-open-questions), E11).
- Home-screen widget (`:platform:widget`) and loopback watch server (`:platform:watch-server`), E11.
