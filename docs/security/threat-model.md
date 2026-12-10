# Threat Model (`ddiary`)

Scope: meal photo/text LLM analysis and external data boundaries. See [docs/spec.md](../spec.md), [docs/architecture.md](../architecture.md), and [docs/adr/](../adr/) for existing design decisions.

## OWASP Top 10 for LLM Applications (2025) — Top Risks
- **LLM01 Prompt Injection:** Untrusted meal text or text embedded in meal photos attempting to elicit insulin dosing advice or bypass the output schema. Mitigated by strict JSON Schema outputs, `MealVisionAnalyzer` guardrails, and human-in-the-loop confirmation ([ADR 0001](../adr/0001-architecture-and-ai-boundary.md)).
- **LLM02 Sensitive Information Disclosure:** Leakage of health history, PII, or BYO API keys. Mitigated by never transmitting glucose history or PII to an LLM ([spec 7.4](../spec.md#74-safety-privacy-and-resilience-level-a)), storing keys only in platform secure storage, wrapping keys in `:core:domain` `ApiKey` (which masks secrets in `toString()` and uses static validation error messages), and scanning diffs with `gitleaks`.
- **LLM05 Improper Output Handling:** Malformed JSON, implausible/negative macros, or inconsistent calories from an LLM. Mitigated by schema/bounds validation, discarding model `kcal` in favor of deterministic `:core:domain` math, and draft-only output ([ADR 0001](../adr/0001-architecture-and-ai-boundary.md)).
- **LLM09 Misinformation:** Inaccurate portion or macro estimates. Mitigated by surfacing confidence/assumptions, component-level editing, and requiring explicit user confirmation before saving ([spec 7.3](../spec.md#73-human-in-the-loop-request-persistence-and-iterative-refinement-level-a)).

## Trust Boundaries & Untrusted Inputs
All external data crosses a trust boundary and must be validated/sanitized before storage or display (see [docs/architecture.md](../architecture.md) for ports and [ADR 0003](../adr/0003-storage.md) for storage):
- **LLM responses:** Untrusted JSON/text from external providers; validated in `:meal-ai`, never auto-saved.
- **Meal photos & user text:** Untrusted multimodal payloads; resized/compressed and never combined with health history.
- **Nightscout HTTP:** Remote server responses; validate glucose plausibility, timestamps, and provenance deduplication.
- **Local companion events API (`127.0.0.1` / `::1`):** Read-only loopback HTTP journal on the same phone ([local-events-api-v1.md](../specs/local-events-api-v1.md), [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md)). Cleartext HTTP is allowed **only** for `127.0.0.1` and `::1` via Android Network Security Config (`cleartextTrafficPermitted="false"` globally). Because loopback has no authentication, **source pinning** mitigates spoofing or unintended reinstalls: pin `source_id` on the first successful sync; if `source_id` changes later, halt sync and surface a "new source installation" state requiring explicit user confirmation before resetting the cursor and importing (never reset silently); HTTP `410` with the same `source_id` restarts from `after=0` automatically. Validate all JSON payloads, units, bounds, and revisions at the boundary, and treat meal `analysis` as opaque text (never parse as trusted structure or execute).
- **xDrip+ broadcast intents:** Inter-app Android broadcasts; treat extras as untrusted and validate bounds/provenance.
- **Health Connect data:** Third-party app records; validate ranges, timestamps, and source provenance.
- **Local watch server (`127.0.0.1`):** Loopback HTTP surface reachable by other local apps; bind strictly to loopback, expose read-only edition-scoped payloads ([spec 8.2](../spec.md#82-local-server-for-smartwatches-xiaomi-amazfit--zepp-os-mixed-levels-a-b-f)), and never accept write/dosing commands.
- **NFC pen data:** Hardware tag payloads; validate dose ranges, timestamps, and air-shot flags before persisting.

## Lethal Trifecta Analysis
- **Broken vertex by design — Private Data Access:** Glucose history, insulin logs, and PII are never sent to an LLM ([spec 7.4](../spec.md#74-safety-privacy-and-resilience-level-a)); only the current meal photo/text crosses the LLM boundary.
- **Defense in depth:** The LLM also has no autonomous tool/write capability — every estimate is an editable draft requiring user confirmation.
