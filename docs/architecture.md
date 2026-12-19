# ddiary Architecture

> **References:** [docs/spec.md](spec.md) (functional specification), [AGENTS.md](../AGENTS.md) (rules & commands), and ADRs ([0001](adr/0001-architecture-and-ai-boundary.md), [0002](adr/0002-store-and-full-editions.md), [0003](adr/0003-storage.md), [0004](adr/0004-shared-level-a-ui-and-localization.md), [0005](adr/0005-local-companion-loopback-ingestion.md), [0006](adr/0006-openai-compat-llm-adapter.md), [0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)).

---

## 1. Architectural Goals and Invariants

1. **Local-first and offline autonomy:** on-device SQLite via **SQLDelight** is the single source of truth; core features work offline.
2. **Gradle-level edition separation (`store` and `full`):** `:app-store` depends only on **Level A** modules (no glucose/dose interpretation); `:app-full` adds **Level B** and **Level F** modules. Level A remains extractable into a separate repository.
3. **KMP core + thin platform adapters:** domain logic, storage, analytics, modeling, forecasting, calibration, and HTTP clients live in **Kotlin Multiplatform (`commonMain`)** and run fast JVM tests. Android APIs live in dedicated Android adapter modules behind KMP ports so a future `iosApp` can plug in iOS equivalents without changing shared modules.
4. **Evolvable forecast model:** forecasting sits behind a versioned interface (`GlucoseForecastEngine`) decoupled from storage and UI.
5. **Stream-ready local storage:** every table carries UUID, UTC timestamp + offset in seconds, provenance, and soft-delete metadata for future sync.

---

## 2. Module Structure and Dependency Rules

### 2.1. Module Dependency Graph

<!-- BEGIN GENERATED: arch-map -->
*Generated from Section 2.2 Module Catalog and `settings.gradle.kts` (`node scripts/arch-map.js --write`). Solid green nodes are implemented; dashed gray nodes are planned.*

#### Module Dependency Graph

```mermaid
flowchart TD
    subgraph App["App — Composition Roots"]
        APP_STORE[":app-store [C11, Android]"]
        APP_FULL[":app-full [C11, Android]"]
    end

    subgraph LevelF["Level F — Modeling & Direct CGM (full only)"]
        DATA_F[":data-f [C08, KMP]"]
        MODEL[":model [C08, KMP]"]
        FORECAST[":forecast [C09, KMP]"]
        CGM_DIRECT[":cgm-direct [C11, Android]"]
        CALIBRATION[":calibration [C08, KMP]"]
        UI_FULL[":ui-full [C10, Android]"]
    end

    subgraph LevelB["Level B — Analytics & Thresholds (full only)"]
        INSIGHTS[":insights [C07, KMP]"]
    end

    subgraph LevelA["Level A — Core, Diary, UI & Platform Adapters (store + full)"]
        CORE_COMMON[":core:common [C01, KMP]"]
        CORE_DOMAIN[":core:domain [C01, KMP]"]
        CORE_DATA[":core:data [C03, KMP]"]
        INGEST_LOCAL_EVENTS[":ingest:local-events [C06, KMP]"]
        INGEST_HEALTHCONNECT[":ingest:healthconnect [C06, Android]"]
        INGEST_NIGHTSCOUT[":ingest:nightscout [C06, KMP]"]
        INGEST_XDRIP[":ingest:xdrip [C06, Android]"]
        FOOD_OPENFOODFACTS[":food:openfoodfacts [C06, KMP]"]
        DIARY[":diary [C04, KMP]"]
        LLM[":llm [C05, KMP]"]
        LLM_OPENAI_COMPAT[":llm:openai-compat [C05, KMP]"]
        MEAL_AI[":meal-ai [C05, KMP]"]
        UI_CORE[":ui-core [C10, Android]"]
        PLATFORM_NFC_PEN[":platform:nfc-pen [C06, Android]"]
        PLATFORM_KEYSTORE[":platform:keystore [C06, Android]"]
        PLATFORM_LOGGING[":platform:logging [C06, Android]"]
        PLATFORM_BACKGROUND[":platform:background [C11, Android]"]
        PLATFORM_WIDGET[":platform:widget [C11, Android]"]
        PLATFORM_WATCH_SERVER[":platform:watch-server [C11, Android]"]
    end

    subgraph Dev["Dev — Developer Tools & Verification (not shipped)"]
        TOOLS_MEAL_AI_CLI[":tools:meal-ai-cli [C05, JVM]"]
        ARCH_TEST[":arch-test [C02, JVM]"]
    end

    CORE_DOMAIN --> CORE_COMMON
    CORE_DATA --> DIARY
    CORE_DATA --> CORE_DOMAIN
    CORE_DATA --> CORE_COMMON
    INGEST_LOCAL_EVENTS --> CORE_DOMAIN
    INGEST_LOCAL_EVENTS --> CORE_COMMON
    INGEST_HEALTHCONNECT --> CORE_DOMAIN
    INGEST_HEALTHCONNECT --> CORE_COMMON
    INGEST_NIGHTSCOUT --> CORE_DOMAIN
    INGEST_NIGHTSCOUT --> CORE_COMMON
    INGEST_XDRIP --> CORE_DOMAIN
    INGEST_XDRIP --> CORE_COMMON
    FOOD_OPENFOODFACTS --> DIARY
    FOOD_OPENFOODFACTS --> CORE_DOMAIN
    FOOD_OPENFOODFACTS --> CORE_COMMON
    DIARY --> CORE_DOMAIN
    DIARY --> CORE_COMMON
    LLM --> CORE_COMMON
    LLM_OPENAI_COMPAT --> LLM
    LLM_OPENAI_COMPAT --> CORE_COMMON
    MEAL_AI --> LLM
    MEAL_AI --> CORE_DOMAIN
    MEAL_AI --> CORE_COMMON
    UI_CORE --> DIARY
    UI_CORE --> MEAL_AI
    UI_CORE --> CORE_DOMAIN
    UI_CORE --> CORE_COMMON
    PLATFORM_NFC_PEN --> CORE_DOMAIN
    PLATFORM_NFC_PEN --> CORE_COMMON
    PLATFORM_KEYSTORE --> CORE_COMMON
    PLATFORM_LOGGING --> CORE_COMMON
    PLATFORM_BACKGROUND --> CORE_COMMON
    PLATFORM_WIDGET --> UI_CORE
    PLATFORM_WIDGET --> DIARY
    PLATFORM_WIDGET --> CORE_DOMAIN
    PLATFORM_WIDGET --> CORE_COMMON
    PLATFORM_WATCH_SERVER --> DIARY
    PLATFORM_WATCH_SERVER --> CORE_DOMAIN
    PLATFORM_WATCH_SERVER --> CORE_COMMON
    INSIGHTS --> DIARY
    INSIGHTS --> CORE_DOMAIN
    INSIGHTS --> CORE_COMMON
    DATA_F --> CORE_DOMAIN
    DATA_F --> CORE_COMMON
    MODEL --> DATA_F
    MODEL --> DIARY
    MODEL --> CORE_DOMAIN
    MODEL --> CORE_COMMON
    FORECAST --> MODEL
    FORECAST --> CORE_DOMAIN
    FORECAST --> CORE_COMMON
    CGM_DIRECT --> PLATFORM_BACKGROUND
    CGM_DIRECT --> CORE_DOMAIN
    CGM_DIRECT --> CORE_COMMON
    CALIBRATION --> DATA_F
    CALIBRATION --> DIARY
    CALIBRATION --> CORE_DOMAIN
    CALIBRATION --> CORE_COMMON
    UI_FULL --> UI_CORE
    UI_FULL --> LevelB
    UI_FULL --> LevelF
    UI_FULL --> CORE_DOMAIN
    UI_FULL --> CORE_COMMON
    APP_STORE --> LevelA
    APP_FULL --> LevelA
    APP_FULL --> LevelB
    APP_FULL --> LevelF
    TOOLS_MEAL_AI_CLI --> CORE_COMMON
    TOOLS_MEAL_AI_CLI --> CORE_DOMAIN
    TOOLS_MEAL_AI_CLI --> LLM
    TOOLS_MEAL_AI_CLI --> LLM_OPENAI_COMPAT
    TOOLS_MEAL_AI_CLI --> MEAL_AI

    classDef implemented fill:#e8f5e9,stroke:#2e7d32,stroke-width:2px,color:#1b5e20
    classDef planned fill:#f5f5f5,stroke:#757575,stroke-dasharray:5 5,color:#424242
    class CORE_COMMON,CORE_DOMAIN,CORE_DATA,INGEST_LOCAL_EVENTS,FOOD_OPENFOODFACTS,DIARY,LLM,LLM_OPENAI_COMPAT,MEAL_AI,UI_CORE,PLATFORM_NFC_PEN,PLATFORM_KEYSTORE,PLATFORM_LOGGING,PLATFORM_BACKGROUND,PLATFORM_WIDGET,INSIGHTS,DATA_F,CGM_DIRECT,CALIBRATION,UI_FULL,APP_STORE,APP_FULL,TOOLS_MEAL_AI_CLI,ARCH_TEST implemented
    class INGEST_HEALTHCONNECT,INGEST_NIGHTSCOUT,INGEST_XDRIP,PLATFORM_WATCH_SERVER,MODEL,FORECAST planned
```

#### Runtime Data Flow

```mermaid
flowchart LR
    subgraph Sources["Data Sources"]
        INGEST_LOCAL_EVENTS[":ingest:local-events (source-pull)"]
        INGEST_HEALTHCONNECT[":ingest:healthconnect (source-pull)"]
        INGEST_NIGHTSCOUT[":ingest:nightscout (source-pull)"]
        INGEST_XDRIP[":ingest:xdrip (source-push)"]
        PLATFORM_NFC_PEN[":platform:nfc-pen (source-push)"]
    end
    subgraph EntryServices["Router, Entry Services & Ports"]
        DIARY[":diary (router / entry services)"]
    end
    subgraph Storage["Persistence Adapter & Storage"]
        CORE_DATA[":core:data (SQLDelight adapter)"]
        SQLITE_DB["SQLite Database"]
    end
    subgraph Analytics["Analytics & Alerts"]
        INSIGHTS[":insights (use-case)"]
    end
    subgraph Surfaces["UI, Widget & Watch"]
        UI_CORE[":ui-core (ui)"]
        UI_FULL[":ui-full (ui)"]
        PLATFORM_WIDGET[":platform:widget (widget)"]
        PLATFORM_WATCH_SERVER[":platform:watch-server (watch)"]
    end
    subgraph MealAi["Meal AI & LLM Path"]
        MEAL_AI[":meal-ai (meal-ai)"]
        LLM[":llm (llm)"]
        LLM_OPENAI_COMPAT[":llm:openai-compat (llm-adapter)"]
    end

    INGEST_LOCAL_EVENTS -->|"per-entity inputs"| DIARY
    INGEST_HEALTHCONNECT -->|"per-entity inputs"| DIARY
    INGEST_NIGHTSCOUT -->|"per-entity inputs"| DIARY
    INGEST_XDRIP -->|"per-entity inputs"| DIARY
    PLATFORM_NFC_PEN -->|"per-entity inputs"| DIARY
    UI_CORE -->|"manual entry"| DIARY
    UI_FULL -->|"manual entry"| DIARY
    DIARY -->|"repository ports"| CORE_DATA
    CORE_DATA --> SQLITE_DB
    DIARY -->|"queries / change stream"| UI_CORE
    DIARY -->|"queries / change stream"| UI_FULL
    DIARY -->|"ports / change stream"| INSIGHTS
    DIARY -->|"ports / change stream"| PLATFORM_WIDGET
    DIARY -->|"ports / change stream"| PLATFORM_WATCH_SERVER
    INSIGHTS --> UI_CORE
    INSIGHTS --> UI_FULL
    UI_CORE -->|"MealVisionAnalyzer"| MEAL_AI
    UI_FULL -->|"MealVisionAnalyzer"| MEAL_AI
    MEAL_AI -->|"LlmClient / policy"| LLM
    LLM -->|"LlmClient port"| LLM_OPENAI_COMPAT
    MEAL_AI -->|"confirmed MealDraft -> MealEntryService"| DIARY

    classDef implemented fill:#e8f5e9,stroke:#2e7d32,stroke-width:2px,color:#1b5e20
    classDef planned fill:#f5f5f5,stroke:#757575,stroke-dasharray:5 5,color:#424242
    class INGEST_LOCAL_EVENTS,PLATFORM_NFC_PEN,DIARY,CORE_DATA,INSIGHTS,UI_CORE,UI_FULL,PLATFORM_WIDGET,MEAL_AI,LLM,LLM_OPENAI_COMPAT implemented
    class INGEST_HEALTHCONNECT,INGEST_NIGHTSCOUT,INGEST_XDRIP,PLATFORM_WATCH_SERVER planned
```
<!-- END GENERATED: arch-map -->

### 2.2. Module Catalog (KMP vs Android)

Feature specifications live in [docs/spec.md](spec.md); this catalog is the single machine-readable module graph enforced by the Gradle check (`T02.2`), `:arch-test` (`T02.24`), and `scripts/arch-map.js` (`T02.25`).

| Module | Level | Target | Component | Runtime role | Allowed project dependencies | Responsibility |
| :--- | :---: | :---: | :---: | :---: | :--- | :--- |
| `:core:common` | A | **KMP** | `C01` | `common` | `none` | Technical cross-cutting types and ports: redacted secret (`ApiKey`), `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator`, `AppLocale`, logging foundation (`Logger`, `LogRecord`, `RedactedError`, `TraceId`, `LogEventCode`, `Severity`) ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md), [ADR 0008](adr/0008-error-logging-foundation.md)) |
| `:core:domain` | A | **KMP** | `C01` | `domain` | `:core:common` | T1D domain concepts with subdomain packages (`glucose`, `insulin`, `meal`) plus shared root types (`EventTime`, `SourceId`, `DomainError`, source ports): explicit value types, pure plausibility & air-shot rules, deterministic `kcal`/portion math, `MealDraft`, and `FoodDefaultsSource` ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:core:data` | A | **KMP** | `C03` | `storage` | `:diary`, `:core:domain`, `:core:common` | Level A SQLDelight database, SQLDelight implementations of `:diary` repository and change-stream ports, `(source, external_id)` dedup/revision-aware upsert, and reactive change streams; wired only by composition roots ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:ingest:local-events` | A | **KMP** | `C06` | `source-pull` | `:core:domain`, `:core:common` | Local companion loopback HTTP `PullSource` adapter (Ktor) emitting typed per-entity glucose, insulin, and meal events for `:diary`'s router ([ADR 0005](adr/0005-local-companion-loopback-ingestion.md), [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:ingest:healthconnect` | A | **Android** | `C06` | `source-pull` | `:core:domain`, `:core:common` | Google Health Connect `PullSource` adapters emitting typed glucose and activity events for `:diary`'s router |
| `:ingest:nightscout` | A | **KMP** | `C06` | `source-pull` | `:core:domain`, `:core:common` | Nightscout HTTP `PullSource` adapter (Ktor) decoding protocol into source-neutral glucose inputs only |
| `:ingest:xdrip` | A | **Android** | `C06` | `source-push` | `:core:domain`, `:core:common` | xDrip+ broadcast `PushSource` adapter decoding broadcasts into source-neutral glucose inputs only |
| `:food:openfoodfacts` | A | **KMP** | `C06` | `food-adapter` | `:diary`, `:core:domain`, `:core:common` | Open Food Facts Ktor `BarcodeFoodLookup` adapter: v2 product read by barcode, strict per-100 g macro parsing at the boundary (injected engine; never `:llm` or `:meal-ai`; [D176](journal.md)) |
| `:diary` | A | **KMP** | `C04` | `use-case` | `:core:domain`, `:core:common` | Per-entity entry services (`GlucoseEntryService`, `InsulinEntryService`, `MealEntryService` — single write path for manual and automatic inputs), multi-entity ingestion router, repository & change-stream ports, history/search, air-shot hygiene, and basal reminder logic ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:llm` | A | **KMP** | `C05` | `llm` | `:core:common` | Generic provider-neutral LLM layer: `LlmClient` port (`Llm*`, `LlmTransportException`), structured-output JSON Schema enforcement, validation retries, call budget, timeouts/retries, untrusted-data wrapping, and mandatory app-wide output policy hook (`DosingAdviceGuardrail`); zero food/T1D knowledge ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:llm:openai-compat` | A | **KMP** | `C05` | `llm-adapter` | `:llm`, `:core:common` | OpenAI-compatible Ktor `LlmClient` transport adapter ([ADR 0006](adr/0006-openai-compat-llm-adapter.md), [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:meal-ai` | A | **KMP** | `C05` | `meal-ai` | `:llm`, `:core:domain`, `:core:common` | Meal adapter over `:llm` — meal prompts, meal JSON Schema, allowlist read-only nutrition tools, meal invariants, mapping validated output to `:core:domain` `MealDraft`/`MealComponent`, `MealAnalysisCache` port (no HTTP/provider SDKs; [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)) |
| `:ui-core` | A | **Android** | `C10` | `ui` | `:diary`, `:meal-ai`, `:core:domain`, `:core:common` | Shared Level A Compose theme, accessibility, multilingual string resources & locale resolution, unit formatting, the chart canvas (6-hour default view over 3 loaded days), and shared Level A screens ([ADR 0004](adr/0004-shared-level-a-ui-and-localization.md); reads/writes only via `:diary` and `:meal-ai`, never `:core:data`) |
| `:platform:nfc-pen` | A | **Android** | `C06` | `source-push` | `:core:domain`, `:core:common` | Android NFC smart pen tap reader (NovoPen 6 / Echo Plus, clean implementation) decoding the pen protocol into source-neutral pen dose readings only ([ADR 0010](adr/0010-nfc-smart-pen-reading.md)) |
| `:platform:keystore` | A | **Android** | `C06` | `platform-adapter` | `:core:common` | Android Keystore implementation of `SecureSecretStore` |
| `:platform:logging` | A | **Android** | `C06` | `platform-adapter` | `:core:common` | Android rotating-file `Logger` implementation (private storage, 14-day/5 MB retention, repeat aggregation, uncaught-crash handler; wired by both apps; [ADR 0008](adr/0008-error-logging-foundation.md)) |
| `:platform:background` | A | **Android** | `C11` | `platform-adapter` | `:core:common` | Foreground service, Doze-proof sync tick (exact alarm, bounded wake lock), boot start and ongoing notification hosting the jobs each app registers (`BackgroundJob`, `OngoingNotificationContent`); one service per app, which `full`'s Level F BLE work joins ([ADR 0009](adr/0009-background-service-and-tick.md)) |
| `:platform:widget` | A | **Android** | `C11` | `widget` | `:ui-core`, `:diary`, `:core:domain`, `:core:common` | Jetpack Glance home-screen widget adapter (reads `:diary` repository & change-stream ports only; never depends on `:core:data`) |
| `:platform:watch-server` | A | **Android** | `C11` | `watch` | `:diary`, `:core:domain`, `:core:common` | On-device local HTTP server adapter for smartwatches (reads `:diary` repository & change-stream ports only; never depends on `:core:data`) |
| `:insights` | B | **KMP** | `C07` | `use-case` | `:diary`, `:core:domain`, `:core:common` | Glycemic metrics (TIR/TBR/GMI, AGP), app-computed delta/trend, threshold alerts, and "no glucose data" alert (`full` only; reads `:diary` ports & change streams) |
| `:data-f` | F | **KMP** | `C08` | `storage` | `:core:domain`, `:core:common` | Level F SQLDelight database (sensor sessions and per-minute factory readings from the Libre 2 epic; calibration points, unexplained rises, model snapshots with their epics; [spec 0009](specs/0009-data-f.md)) |
| `:model` | F | **KMP** | `C08` | `model` | `:data-f`, `:diary`, `:core:domain`, `:core:common` | Physiological parameters (ISF, $K_{\text{carb}}$, personal timings, IOB/COB) and rise detector (reads Level A via `:diary` ports) |
| `:forecast` | F | **KMP** | `C09` | `model` | `:model`, `:core:domain`, `:core:common` | Versioned `GlucoseForecastEngine`, What-if simulation, predictive alerts, and backtesting |
| `:cgm-direct` | F | **Android** | `C11` | `source-push` | `:platform:background`, `:core:domain`, `:core:common` | Direct Libre 2 NFC/BLE sensor communication with the external OOP2 decryptor (no keys or crypto), sensor lifecycle, and the long-lived BLE job of the `full` background service, emitting factory readings only (raw -> `:data-f` -> calibration -> `GlucoseEntryService` pipeline owned by `:calibration`; [ADR 0011](adr/0011-direct-libre2-reading-with-oop2.md), [spec 0008](specs/0008-cgm-direct.md)) |
| `:calibration` | F | **KMP** | `C08` | `model` | `:data-f`, `:diary`, `:core:domain`, `:core:common` | Direct CGM pipeline and the fading meter offset lens (rate guard, sensor-bound, reversible) writing calibrated glucose via `:diary`'s `GlucoseEntryService` ([spec 0010](specs/0010-calibration.md)) |
| `:ui-full` | F | **Android** | `C10` | `ui` | `:ui-core`, Level B, Level F, `:core:domain`, `:core:common` | `full`-only Compose UI: Level B/F stat tiles, range colours, What-if control, Analytics, and `full` Settings sections ([ADR 0004](adr/0004-shared-level-a-ui-and-localization.md) amendment) |
| `:app-store` | App (A) | **Android** | `C11` | `app` | `Level A` | Composition root wiring Level A modules only |
| `:app-full` | App (A+B+F) | **Android** | `C11` | `app` | `Level A, Level B, Level F` | Composition root wiring Levels A, B, and F |
| `:tools:meal-ai-cli` | Dev | **JVM** | `C05` | `dev` | `:core:common`, `:core:domain`, `:llm`, `:llm:openai-compat`, `:meal-ai` | Developer CLI for live meal-analysis runs against cloud providers or Ollama (not part of `:app-store` or `:app-full`; uses `ktor-client-cio`) |
| `:arch-test` | Dev | **JVM** | `C02` | `dev` | `none` | Konsist architectural boundary, domain-concept ownership, and library placement tests (dev-only) |

### 2.3. Edition Dependency Rule and Fitness Check
- **Allowed dependency directions:** `A -> A`; `B -> A, B`; `F -> A, B, F`; `:app-store -> A` only; `:app-full -> A, B, F`.
- **`Dev` level rule:** no `App`, `A`, `B`, or `F` module may depend on a `Dev` module; `Dev` modules may depend on Level A modules as declared in the Section 2.2 catalog.
- **Verification scope:** every included Gradle subproject must appear in the Section 2.2 Module Catalog (closed by default), every declared `project(...)` dependency must be permitted by its `Allowed project dependencies` entry, `:app-store` and **all Level A modules** are checked against direct and **transitive** dependencies on Level B or Level F modules, and `:app-store` must carry zero Level B/F permissions.
- **Automated enforcement:** the catalog-driven Gradle dependency fitness check (`T02.2`, `checkModuleDependencies`) **must** be active before adding any Level B (`C07`) or Level F (`C08`) module.
- **No runtime hiding in `store`:** runtime flags (`FeatureCapabilities`) are never used to hide B/F features in `:app-store`; they exist only for user settings inside `:app-full`.

### 2.4. Components and Module Mapping

Work is organized into permanent architectural **components** (`C01`–`C11`, like Jira projects) and closable vertical **feature epics** ([docs/epics.md](epics.md)). Components are permanent and **have no status**; new tasks (features, bugs, tech debt) continue to be filed under them. A task's ID prefix is its primary component (e.g., `T03.2` belongs primarily to `C03`) and **never changes** ([docs/tasks/README.md](tasks/README.md)).

| Component | Name | Modules / Paths | Level / Edition | Specs & ADRs |
| :--- | :--- | :--- | :--- | :--- |
| `C01` | Core Domain Foundations | `:core:common`, `:core:domain` | Level A (`store` + `full`) | [0001-core-domain.md](specs/0001-core-domain.md), [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md), [ADR 0008](adr/0008-error-logging-foundation.md) |
| `C02` | Engineering Harness & Process | `build.gradle.kts`, `:arch-test`, `scripts/`, `.github/workflows/`, `AGENTS.md`, `.claude/skills/` | Cross-cutting (`store` + `full`) | [ADR 0002](adr/0002-store-and-full-editions.md), [AGENTS.md](../AGENTS.md) |
| `C03` | Level A Storage Adapter | `:core:data` | Level A (`store` + `full`) | [0003-core-data.md](specs/0003-core-data.md), [ADR 0003](adr/0003-storage.md), [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md) |
| `C04` | Diary Entry Services, History & Data Hygiene | `:diary` | Level A (`store` + `full`) | [0004-diary.md](specs/0004-diary.md), [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md) |
| `C05` | Generic LLM Layer & AI Meal Analysis | `:llm`, `:llm:openai-compat`, `:meal-ai`, `:tools:meal-ai-cli` | Level A (`store` + `full`; CLI is dev-only) | [0002-meal-ai.md](specs/0002-meal-ai.md), [ADR 0001](adr/0001-architecture-and-ai-boundary.md), [ADR 0006](adr/0006-openai-compat-llm-adapter.md), [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md), [threat-model.md](security/threat-model.md) |
| `C06` | Level A Ingestion & Platform Adapters | `:ingest:local-events`, `:ingest:healthconnect`, `:ingest:nightscout`, `:ingest:xdrip`, `:food:openfoodfacts`, `:platform:nfc-pen`, `:platform:keystore`, `:platform:logging` | Level A (`store` + `full`) | [0005-ingestion-and-platform.md](specs/0005-ingestion-and-platform.md), [local-events-api-v1.md](specs/local-events-api-v1.md), [ADR 0005](adr/0005-local-companion-loopback-ingestion.md), [ADR 0008](adr/0008-error-logging-foundation.md), [threat-model.md](security/threat-model.md) |
| `C07` | Level B Glycemic Analytics & Alerts | `:insights` | Level B (`full` only) | [ADR 0002](adr/0002-store-and-full-editions.md), [spec 6.9](spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only) |
| `C08` | Level F Data, Calibration & Physiological Model | `:data-f`, `:calibration`, `:model` | Level F (`full` only) | [ADR 0003](adr/0003-storage.md), [0009-data-f.md](specs/0009-data-f.md), [0010-calibration.md](specs/0010-calibration.md), [spec 2.4](spec.md#24-calibrating-a-new-sensor-with-a-glucometer-level-f-full-only), [spec 6.1–6.5](spec.md#61-model-goal-and-concept-level-f-full-only) |
| `C09` | Level F Forecast Engine, What-if & Live Alerts | `:forecast` | Level F (`full` only) | [spec 6.6–6.8](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only) |
| `C10` | Shared UI Foundations & Chart | `:ui-core`, `:ui-full` (`full` only) | Level A (`store` + `full`) | [ADR 0004](adr/0004-shared-level-a-ui-and-localization.md), [spec 2.3](spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [spec 8.3](spec.md#83-multilingual-localization-level-a) |
| `C11` | Android Apps, Widget, Watch Server & Direct CGM | `:app-store`, `:app-full`, `:platform:background`, `:platform:widget`, `:platform:watch-server`, `:cgm-direct` | Mixed (Level A for `:app-store`, `:platform:background`, `:platform:widget`, `:platform:watch-server`; A + B + F for `:app-full`; Level F, `full` only for `:cgm-direct`) | [ADR 0001](adr/0001-architecture-and-ai-boundary.md), [ADR 0002](adr/0002-store-and-full-editions.md), [ADR 0009](adr/0009-background-service-and-tick.md), [spec 8](spec.md#8-widget-smartwatch-integration-and-localization-mixed-levels-a-b-f), [spec 9](spec.md#9-editions-store-and-full), [ADR 0008](adr/0008-error-logging-foundation.md), [ADR 0011](adr/0011-direct-libre2-reading-with-oop2.md), [0008-cgm-direct.md](specs/0008-cgm-direct.md) |

**Nested `AGENTS.md` convention:** Each component may optionally place a nested `AGENTS.md` inside its module folder (for example, `core/data/AGENTS.md`). A nested `AGENTS.md` adds only component-specific workflow guidance (checks, test approach, review checklist) and **never** contradicts the root [AGENTS.md](../AGENTS.md) — the root file stays the law. Planners read the nested `AGENTS.md` of every component a task touches before planning, and reviewers check compliance with each of them.

---

## 3. Domain Types, Validation, and Ports

### 3.1. Core Domain Types (`:core:domain`)
Per [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md), `:core:domain` holds **only** T1D domain concepts organized by subdomain packages, while technical cross-cutting utilities live in `:core:common`:

- **Root (`com.ddiary.domain`):** types shared by subpackages: `DomainError` (typed domain/port failures), `EventTime` (UTC epoch milliseconds + UTC offset in seconds; local time derived without consulting system timezone), `SourceId` (extensible value type with known-source constants), and `PullSource` / `PullBatch` / `PullResult` / `SourceEvent` (per-entity events live in their entity subpackages; `PushSource` arrives with its first user).
- **`glucose` (`com.ddiary.domain.glucose`):** `GlucoseValue` (canonical `mg/dL` with deterministic `mmol/L` conversion), pure plausibility rules (`RawGlucoseReading`, `GlucoseSourceFlag`, `GlucosePlausibilityStatus`, `classifyGlucosePlausibility` — applied by `GlucoseEntryService`), and `DisplayUnit` (`MG_DL`, `MMOL_L`).
- **`insulin` (`com.ddiary.domain.insulin`):** `InsulinUnits` (non-negative finite dose in U), `InjectionSite` (`InjectionSite(val value: String)` with built-in `ABDOMEN`, `ARM`, `THIGH`, extensible like `SourceId` for custom sites and lipodystrophy zones, optional on insulin records) with an optional `InjectionSide` (`LEFT`, `RIGHT`; [spec 3.1.1](spec.md#311-record-fields-level-a)), and pure air-shot detection rules (applied by `InsulinEntryService`).
- **`meal` (`com.ddiary.domain.meal`):** `Macronutrients` (deterministic `kcal = carbs * 4 + protein * 4 + fat * 9`), `NaturalUnit` (an open value with built-in codes, extensible like `SourceId`), `MealComponent` (with optional grams per unit, texture, dish mark, and macro source), `MealDraft` (editable draft shared by manual entry and AI, with optional meal duration and a whole-meal portion factor), `FoodDefaultItem`, `PortionConversion`, portion conversion/scaling math, and the `FoodDefaultsSource` port.
- **Technical shared kernel (`:core:common`, [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)):** `ApiKey` (generalized redacted secret value, also used for Nightscout tokens), `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator` (pure interfaces only — no system clock or timezone implementation), and `AppLocale` (user setting consumed by UI and LLM language selection).

### 3.2. Data Hygiene: Implausible Glucose & Air Shots *(Level A)*
- **Glucose plausibility (`GlucoseEntryService` in `:diary`):** plausible range is **30–500 mg/dL**; every reading gets status `OK | OUT_OF_RANGE | IMPLAUSIBLE | LO | HI` via `:core:domain`'s pure `classifyGlucosePlausibility`, which tells manual from automatic readings by `SourceId`.
  - `IMPLAUSIBLE` readings (automatic sources) are stored for auditability, hidden from the chart, and excluded from analytics and forecasting.
  - `OUT_OF_RANGE` readings (manual) are included and marked; `GlucoseEntryService` writes them only after explicit confirmation.
  - Sensor `LO` / `HI` readings are stored and shown on the chart as distinct markers (see [docs/spec.md Section 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a)).
- **Air-shot detection (`InsulinEntryService` in `:diary`):** automatic air-shot detection is Level A data hygiene marking priming shots that did not actually occur as injections (pure rules in `:core:domain`, applied by `InsulinEntryService`; see [docs/spec.md Section 3.1.3](spec.md#313-air-shot--priming-handling-level-a--data-hygiene)).

### 3.3. Data Sources (`PullSource` / `PushSource`) and Single Write Path
- **Protocol-only source adapters:** each device/source adapter knows only its protocol and emits source-neutral inputs for its entity (`:platform:nfc-pen` emits insulin doses; `:ingest:xdrip`, `:ingest:nightscout`, and `:cgm-direct` emit glucose readings; multi-entity sources `:ingest:local-events` and `:ingest:healthconnect` emit typed per-entity events dispatched by a small router in `:diary` — composition roots only wire). Generic BLE/NFC transport is split from protocol decoding only when two protocols actually share it.
- **`PullSource`:** `fetchSince(cursor) -> PullResult` — a page (`PullBatch(events, nextCursor, hasMore)`), a changed source installation, or a typed `DomainError`, with source-neutral per-entity events — local companion events API (`:ingest:local-events`), Health Connect (glucose and activity), Nightscout.
- **`PushSource`:** reactive `Flow` — xDrip+ broadcast (and direct CGM in `full`).
- **NFC tap readers:** a pen tap is one bounded read, not a stream: `:platform:nfc-pen`'s `PenTagReader.read(tag)` returns the pen's log or a typed failure, and each app owns one NFC reader-mode switch that routes tags to its readers by technology (pen in both apps, the Libre sensor in `full`; [ADR 0010](adr/0010-nfc-smart-pen-reading.md)).
- **Single write path via per-entity entry services in `:diary` ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)):** `GlucoseEntryService`, `InsulinEntryService`, and `MealEntryService` are the sole write path for both manual UI inputs and automatic sources (`input -> validation & data hygiene (3.2) -> :diary repository port -> :core:data SQLDelight dedup/revision-aware upsert/soft delete`). Nothing writes to Level A SQLite tables by another route.

### 3.4. Two-Layer LLM Boundary (`:meal-ai`)
Per [ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md), generic LLM mechanics and meal-domain logic are split across two Level A KMP modules:

1. **Generic LLM layer (`:llm`, depends only on `:core:common`):** owns the provider-neutral `LlmClient` port and all `Llm*` types (`LlmImage` with `MAX_BYTES = 3.5 MiB`, `LlmMessage`, `LlmToolDefinition`/`LlmToolCall`, `LlmResponseSchema`, `LlmFinishReason`, `LlmUsage`, `LlmRequest`/`LlmResponse`, `LlmStreamEvent`, `LlmTransportException`), structured-output enforcement against a caller-supplied JSON Schema, bounded validation retries, per-operation call budget, timeouts/retries, untrusted-data wrapping, and the **mandatory app-wide output policy hook** where `DosingAdviceGuardrail` applies to every LLM output. Knows nothing about food or T1D. The OpenAI-compatible Ktor transport adapter (`:llm:openai-compat`; [ADR 0006](adr/0006-openai-compat-llm-adapter.md)) implements `LlmClient` with an injected HTTP engine and is backed in offline tests by `FakeLlmClient` and `MockEngine`.
2. **Meal adapter (`:meal-ai`, depends on `:llm`, `:core:domain`, `:core:common`):** owns `MealVisionAnalyzer`, localized meal prompts (`MealPrompts`), `MealDraftSchema`, `MealToolSchemas`, allowlist read-only nutrition tools (`MealToolRegistry`/`RegisteredTool`/`ToolExecutionResult` querying `:core:domain` `FoodDefaultsSource`), meal-specific invariants, `MealConfidence`, `MealAnalysisCache` port (backed by `:core:data`'s `RequestCacheRepository` via composition-root wiring); the barcode lookup is not AI and lives in `:diary` (port) and `:food:openfoodfacts` (adapter, [D176](journal.md)). Maps validated output into `:core:domain` `MealDraft`/`MealComponent` (discarding model `kcal` in favor of deterministic `:core:domain` math), after which the user-confirmed draft follows the same `MealEntryService` path as manual entry.

### 3.5. Forecast Engine (`:forecast`, Level F)
- `GlucoseForecastEngine` is a versioned interface (`modelId`, `modelVersion`) decoupling chart/alerts from model math and allowing alternative models and backtesting.
- Both live forecasting and What-if simulation invoke the same engine to guarantee consistency (see [docs/spec.md Sections 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only) and [6.8](spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)).

---

## 4. Storage Principles (SQLDelight / SQLite)

Concrete SQL tables will be designed test-first during implementation.

1. **Separate database files per level:** Level A owns one SQLite file in `:core:data`; Level F owns a separate SQLite file in `:data-f` (sensor sessions, calibration points, unexplained rise events, model parameter snapshots). Level F reads Level A data strictly through `:diary` ports ([ADR 0007](adr/0007-layered-adapters-and-per-entity-entry-services.md)); backup includes both files.
2. **Calibration isolation:** raw sensor values, sensor sessions, and calibration points live **only** in the `:data-f` database.
3. **Stream-ready columns on every table:** client UUID (`id`), UTC timestamp (ms) + UTC offset (seconds), provenance `(source, external_id)` with uniqueness on `(source, external_id)`, optional `source_revision` for revision-aware upserts, `updated_at_ms`, soft delete (`deleted_at_ms`), and glucose in canonical `mg/dL`. Sync cursors (e.g., `next_after` and pinned `source_id` for `:ingest:local-events`, [ADR 0005](adr/0005-local-companion-loopback-ingestion.md)) are persisted in `:core:data`.
4. **No stored derived values for meals:** manual and AI-created meals always have `>= 1` component; totals and `kcal` are computed in `:core:domain`; a meal and its components sync as a whole. Imported meals without `carbs_g` from the local companion API may store 0 components with verbatim text and optional opaque analysis ([0003-core-data.md](specs/0003-core-data.md)).
5. **Injection site storage:** insulin records store an optional `injection_site` (`TEXT NULL`, mapped to `InjectionSite?`), and an optional `injection_side` (`TEXT NULL`), and user settings store an optional `default_injection_site` (`TEXT NULL`, unset by default; applied on NFC smart-pen imports when configured, editable/clearable later in History; see [spec 3.1.1](spec.md#311-record-fields-level-a) and [spec 5.2](spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f)).
6. **Meal photos as private files:** a meal photo is a file in the app's private storage referenced from the `meal_photo` table (up to 3 per meal); deleting the meal keeps the file for the Undo window and a sweep on app start removes files no meal or cached request refers to (T03.18), and the photo follows the backup decision for health data ([spec 3.2](spec.md#32-meals-level-a)).
7. **Log files, not a database:** error logs are rotating files in the app's private storage — never SQLite — written by `:platform:logging` and excluded from device and cloud backup ([ADR 0008](adr/0008-error-logging-foundation.md)).

---

## 5. Background Processing and Data Flow

- **Edition-agnostic ingestion:** identical in `store` and `full`, triggered by a scheduler in `:app-*` via `PullSource` / `PushSource` adapters feeding source-neutral per-entity inputs into `:diary` entry services (`GlucoseEntryService`, `InsulinEntryService`, `MealEntryService`), which persist through `:core:data` repository adapters.
- **Background service ([ADR 0009](adr/0009-background-service-and-tick.md)):** each app runs one `specialUse` foreground service from `:platform:background`; an exact allow-while-idle alarm ticks about 30 seconds after each new 5-minute reading and runs the jobs the composition root registered (companion sync through the unchanged `SyncSourceUseCase`, widget refresh; later `full`'s Level F BLE job, which adds `connectedDevice`). The widget and the notification read `:diary`'s existing reactive reads.
- **Reactive DB change stream:** chart (`:ui-core`), `:platform:widget`, `:platform:watch-server`, `:insights`, and `:model` subscribe to reactive change-stream ports declared in `:diary` (backed at runtime by `:core:data`, wired by composition roots).
- **`full`-only Level B alerts (`:insights`):** glucose threshold alerts (hypoglycemia/hyperglycemia bounds) and the **"no glucose data" alert** (default 20 min, configurable 15–60 min or disabled; [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b)) run in **`:insights` (`full` only)**. `:insights` subscribes to `:diary`'s change-stream port for incoming glucose readings (evaluating threshold crossings and resetting the staleness clock) and runs a staleness check driven by the `:app-full` scheduler for the "no glucose data" alert. Because `:insights` is a KMP module, it emits alert events with codes and parameters only; `:app-full` renders them into localized notification texts using Android string resources it owns ([ADR 0004](adr/0004-shared-level-a-ui-and-localization.md)). Neither alert exists in `:app-store`.
- **`full`-only Level F live loop (`:forecast`, `:model`):** forecasting, predictive hypoglycemia alerts, and the 30-minute unexplained-rise detector exist **only in `full`** and subscribe to `:diary`'s change-stream port.

---

## 6. UI and Verification Strategy

- **UI:** Jetpack Compose with Unidirectional Data Flow (`StateFlow` / immutable `UiState`), custom Compose `Canvas` chart, and Jetpack Glance in `:platform:widget`.
- **UI data-access rule:** UI modules (Compose screens and ViewModels) and read surfaces (`:platform:widget`, `:platform:watch-server`, `:insights`, `:model`) reach data only through `:diary` use-cases/ports, `:meal-ai`, or `:insights` — never `:core:data`, SQLDelight, database drivers, or source/LLM/platform adapters directly. Composition roots (`:app-store`, `:app-full`) are the only place that wires `:core:data` and concrete adapters.
- **Verification:** fast JVM unit tests across all KMP modules (including in-memory SQLite for `:core:data`/`:data-f` and `FakeLlmClient` safety tests for `:meal-ai`), Konsist architectural boundary tests in `:arch-test`, Kotlin static analysis via `detekt`, the catalog-driven Gradle module dependency fitness check (`checkModuleDependencies`), and unified local verification via `node scripts/check.js`.

### Library Placement Rules

Machine-readable library placement rules enforced by `:arch-test` (`T02.24`):

| Rule | Package prefixes | Allowed modules / selector |
| :--- | :--- | :--- |
| SQLDelight & SQLite drivers | `app.cash.sqldelight.`, `org.sqlite.`, `android.database.sqlite.` | `:core:data`, `:data-f` |
| Ktor HTTP | `io.ktor.` | `:llm:openai-compat`, `:ingest:local-events`, `:ingest:nightscout`, `:food:openfoodfacts`, `:platform:watch-server`, `:tools:meal-ai-cli`, `:app-store`, `:app-full` |
| Android & Compose SDK | `android.`, `androidx.compose.` | `Target = Android or SourceSet = androidMain` |
| UI database, driver & adapter isolation | `app.cash.sqldelight.`, `org.sqlite.`, `android.database.sqlite.`, `com.ddiary.ingest.`, `com.ddiary.food.`, `com.ddiary.llm.openaicompat.`, `com.ddiary.platform.`, `com.ddiary.cgm.` | `Role != ui` |

---

## 7. Open Questions

1. **Cross-source deduplication:** source priority rules and time-matching window (e.g., ±60 s) when overlapping sources report the same reading.
2. **Android background scheduling mechanism:** resolved in [ADR 0009](adr/0009-background-service-and-tick.md) (Proposed; accepted after the overnight phone check) — choice and combination of `WorkManager`, `ForegroundService`, and exact alarms for ingestion, watch server, and the `full` live loop. The requirement is continuous updates at the CGM cadence (about 5 minutes) for monitoring, alerts, and the widget; EP03 syncs only on app open and by Refresh through one `:diary` sync use case that the scheduler will call unchanged; the mechanism is decided at the Widget & Watch Server planning, and the Libre 2 BLE service covers `full` once it lands ([D136](journal.md), [D137](journal.md), [D190](journal.md)).
3. **DI approach:** resolved — manual composition roots in `:app-store` and `:app-full`, no DI library ([D136](journal.md)).
4. **Level F events in Level A timeline/history:** how `full`-only events (such as unexplained rises from `:data-f`) are merged into the Level A chart, history list, and search without Level A depending on Level F (e.g., an event-feed extension point in Level A wired by `:app-full`).
5. **Shared Level A UI module:** resolved — `:ui-core` accepted in [ADR 0004](adr/0004-shared-level-a-ui-and-localization.md) (starts as one Level A module without depending on `:core:data`; chart extracts to its own Level A module when it grows).
6. **Operational tuning constants:** concrete LLM timeouts, retry limits, `max_tokens`, macro upper bounds, flat-trend thresholds, and unexplained-rise thresholds.
