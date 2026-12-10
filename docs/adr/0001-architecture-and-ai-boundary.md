# ADR 0001: KMP Core Layering and Two-Layer AI Boundary

## Status
Accepted (2026-12-09)

## Based on research
none

## Context
`ddiary` must run business logic, validation, analytics, and modeling deterministically on JVM without an Android emulator while remaining portable to a future iOS client.

At the same time, AI meal estimation depends on external multimodal LLM providers (Gemini, OpenAI, Claude) whose outputs are non-deterministic and must never produce insulin dosing advice or unvalidated calorie math. See [docs/architecture.md](../architecture.md) for the module catalog and ports.

## Decision

### 1. KMP Core + Ports, Platform Adapters Outside the Core
- Keep domain types, repositories, diary logic, analytics, modeling, forecasting, calibration, and HTTP clients in Kotlin Multiplatform (`commonMain`).
- Isolate Android-specific APIs (Health Connect, xDrip+ broadcast, NFC smart pens, Android Keystore, Glance widget, local watch server, direct CGM) in dedicated Android adapter modules implementing KMP port interfaces.
- Keep `:app-store` and `:app-full` as thin composition roots that wire modules together.

### 2. Two-Layer LLM Boundary in `:meal-ai`
- **`LlmClient` port (transport layer):**
  - Sends text, optional photo, and JSON Schema and returns raw provider output.
  - Backed by Ktor adapters for Gemini, OpenAI, and Claude plus a deterministic `FakeLlmClient` for tests.
  - The transport port (`LlmClient`, `LlmRequest`, `LlmResponse`, `LlmImage`) and `FakeLlmClient` are implemented in `:meal-ai` ([docs/specs/0002-meal-ai.md](../specs/0002-meal-ai.md)).
- **`MealVisionAnalyzer` service (domain layer):**
  - Owns localized prompts, request caching, manual-entry fallback, and limited validation retries (feeding error text back to the model).
  - Enforces the guardrail: JSON Schema conformance, macros `>= 0` within upper bounds, rejection of insulin dosing advice, and ignoring model `kcal` in favor of deterministic recomputation in `:core:domain`.

## Consequences
- **Positive:** Fast JVM unit tests cover domain, guardrail, and retry logic with zero network calls via `FakeLlmClient`; adding an LLM provider or future iOS adapter requires implementing only a thin port; Android SDK dependencies never leak into shared logic.
- **Negative:** More port interfaces and adapter modules to maintain compared to calling platform or provider SDKs directly from feature code.

## Rejected Alternatives
- **Android-only monolithic core:** Blocks code reuse for a future iOS client and slows down feedback loops by tying domain tests to Android tooling/emulators.
- **One-layer per-provider analyzers:** Duplicates prompts, guardrails, retry handling, and deterministic calorie math across Gemini, OpenAI, and Claude and makes offline testing fragile.
- **Trusting LLM calorie output directly:** Risks inconsistent macros vs. kcal and violates deterministic nutrition math in `:core:domain`.
