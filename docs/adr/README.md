# Architecture Decision Records (ADRs)

ADRs record significant architectural choices for `ddiary`.

## Format

- **File naming:** `NNNN-short-topic.md` (zero-padded 4-digit ID).
- **Required sections:**
  - `## Status` — `Proposed|Accepted|Deprecated (YYYY-MM-DD)` or `Superseded by [ADR NNNN](NNNN-topic.md) (YYYY-MM-DD)` (enforced by `scripts/docs-check.js`).
  - `## Based on research` — links to supporting notes in [docs/research/](../research/), or `none`.
  - `## Context` — problem statement and constraints.
  - `## Decision` — concrete architectural choice.
  - `## Consequences` — positive and negative trade-offs.
  - `## Rejected Alternatives` — options considered and why they were not chosen.

## Index

- [ADR 0001: KMP Core Layering and Two-Layer AI Boundary](0001-architecture-and-ai-boundary.md)
- [ADR 0002: Store and Full Editions via Gradle Modules](0002-store-and-full-editions.md)
- [ADR 0003: Local-First Storage with SQLDelight and Separate Databases per Level](0003-storage.md)
- [ADR 0004: Shared Level A UI and Localization Module (`:ui-core`)](0004-shared-level-a-ui-and-localization.md)
- [ADR 0005: Local Companion Loopback Ingestion (`:ingest:local-events`)](0005-local-companion-loopback-ingestion.md)
- [ADR 0006: OpenAI-Compatible LLM Adapter, Streaming Port, and Dev CLI (`:meal-ai:openai-compat`)](0006-openai-compat-llm-adapter.md)
- [ADR 0007: Layered Adapters and Per-Entity Entry Services](0007-layered-adapters-and-per-entity-entry-services.md)
- [ADR 0008: Error Logging Foundation (`Logger` port, `trace_id`, redaction, rotating files)](0008-error-logging-foundation.md)
- [ADR 0009: Background Service and Sync Tick (`:platform:background`)](0009-background-service-and-tick.md)
- [ADR 0010: NFC Smart Pen Reading (clean protocol implementation, tap reader, per-app NFC routing)](0010-nfc-smart-pen-reading.md)
- [ADR 0011: Direct Libre 2 Reading with the External OOP2 Decryptor (`:cgm-direct`, `:data-f`)](0011-direct-libre2-reading-with-oop2.md)
- [ADR 0014: Forecast Engine Contract, Uncertainty Band and the Single-Engine Rule (`:forecast`)](0014-forecast-engine-contract-and-band.md)
