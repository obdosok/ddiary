# ADR 0008: Error Logging Foundation (`Logger` port, `trace_id`, redaction, rotating files)

## Status

Accepted (2026-12-12)

## Based on research

none

## Context

- [Journal D92](../journal.md) requires every error to be logged with a `trace_id` so the full stack trace and cause chain can be reconstructed; storage location and retention were open and belong to this ADR. Owner decisions of 2026-12-12 refine D92 (logger port in `:core:common`, explicit `trace_id` propagation, `:platform:logging` placement, backup exclusion, no export UI in `EP01`). [Journal D93](../journal.md) requires the ADR to define redaction: `DomainError` keeps the wrapped exception as `cause`, so printing a full stack trace can print cause messages that contain health data.
- Failures come from many sources (sensor data, signal loss, BLE, NFC smart pen, LLM calls, smartwatch requests, storage) and must be reconstructable per operation without leaking health data ([threat model](../security/threat-model.md), local-first: logs must never leave the device — the Lethal Trifecta applies).
- Raw logging is already banned in production sources by `:arch-test` (`println`, `System.out`, `android.util.Log`), and every log path must go through a port so the ban keeps holding.
- `:core:common` has zero project dependencies (ADR 0007), so the logging types must not pull in coroutines or other libraries.
- Repeats (a flapping BLE connection, a retried sync) must not fill the size cap before the retention window ends.

## Decision

### 1. One `Logger` port in `:core:common`

- `Logger` is a port in `:core:common` (`com.ddiary.common`, one public type per file, same pattern as the `T01.12` ports: `Clock`, `IdGenerator`).
- **All** logging goes through this port; nothing writes to stdout/stderr or platform loggers directly.
- The raw-logging ban stays: `println` / `System.out` / `android.util.Log` remain forbidden in production sources and the ban is extended to `printStackTrace()` and `java.util.logging`.

### 2. `trace_id` per entry point

- A `trace_id` is created once per entry point — a user action, a source batch/sync, an LLM call — via `IdGenerator` and carried through **every** layer of that operation, so one id reconstructs the full stack trace and cause chain for that operation.

### 3. Propagation = Option A (explicit parameter)

- Propagation is **Option A: an explicit parameter** (see the table below). Every `log` call includes the id in its `LogRecord`; `log` requires it.
- Option B (coroutine context element) is rejected/deferred: it would add `kotlinx-coroutines-core` to `:core:common` (D48 owner approval + `gradle/verification-metadata.xml` change) and works only inside coroutines — the crash handler and non-suspend callbacks would need an explicit fallback anyway. Option B may later be added behind the same port without breaking callers.

### 4. Record fields (no free-text message)

- Fixed, redaction-safe fields only: `trace_id`, timestamp, severity, event code, an optional `RedactedError`, plus `repeatCount` (default 1).
- `RedactedError` holds the exception type name (fully-qualified where the class exposes one; `simpleName` for local classes, and the fixed literal `Throwable` for anonymous classes) and the redacted stack trace with causes (per Decision 5) instead of two raw strings; its constructor is private and the only factory is `RedactedError.from(throwable)`, which applies redaction internally, so no caller can build one from a raw string (journal D94). `null` means an expected state logged without an attached exception.
- There is **no free-text message field** — a message slot is a leak vector by construction.
- Never present in any record: glucose values, doses, pen reads, sensor values, meal text, LLM request/response bodies, API keys, tokens.

### 5. Redaction (D93)

- A pure function in `:core:common` renders the cause chain as **exception type names + stack frames only**: every cause message is replaced by a fixed `[redacted]` token.
- A line is kept as an exception header only when it is the first line of the trace or carries a `Caused by:`/`Suppressed:` prefix; every other non-frame line is dropped, so a multi-line message continuation (e.g. a JWT-shaped token) can never pass through as a header-shaped line.
- Redacted error data is constructible only via `RedactedError.from(throwable)` (Decision 4), which runs this redaction itself; adapters only ever receive the pre-redacted string, and no adapter can re-materialize a cause message.

### 6. Event-code taxonomy

- Per component and source, lowercase dotted `component.event` codes, e.g. `ble.connection_lost`, `nfc.pen_read_failed`, `llm.timeout`, `watch.request_failed`, `storage.write_failed`.
- UI-owned codes follow the same pattern: `ui.manual_glucose_list_failed` for a UI read failure, and `ui.manual_glucose_save_failed` only for an unexpected save failure that a `:diary` entry service has not already logged (`diary.glucose_write_failed` remains the service's storage code).
- `LogEventCode` is an extensible value type (the `SourceId` pattern — no central enum), so new sources and components add codes without editing a shared list.
- The taxonomy lives in this ADR (Decision 6) and grows with new sources/components.

### 7. Severity separates expected states from failures

- `DEBUG` / `INFO` / `WARN` / `ERROR`: expected states such as sensor signal loss log at `INFO`/`WARN`; real failures log at `ERROR`.
- *Amendment (2026-12-13):* cancellation (`CancellationException`) and fatal `Error` are not failures to log: entry services rethrow them unwrapped and unlogged, so an interrupted operation never produces an `ERROR` record or a typed domain error.

### 8. Aggregation / rate-limiting in the adapter

- The file logger adapter collapses repeats: the same `(eventCode, error.typeName)` repeated inside a time window becomes one record with `repeatCount`, so repeats cannot fill the size cap.

### 9. Logging is not user-facing alerting

- Logging is separate from user alerts: the Level B "no glucose data" alert and glucose threshold alerts are untouched by this ADR. This ADR covers logging only.

### 10. Storage: rotating private files, not SQLite, not a crash service

- Log storage is rotating files in the app's private storage — **not** SQLite, **not** an external crash service (local-first; logs never leave the device).
- Uncaught crashes are written to the same log through the same redaction path.
- Log files are **excluded from device and cloud backup** (owner decision Q5).

### 11. Retention

- 14 days or 5 MB, whichever comes first; re-checked against real volumes once real sources exist.

### 12. Export: manual only, not part of `EP01`

- Export is manual only (the user shares a file), never automatic, and not part of `EP01` (owner decision Q4: no export UI in `EP01`; on debug builds the owner reads logs with `adb shell run-as`). Filed as a separate non-epic task ([T11.26](../tasks/C11/T11.26-manual-log-export.md)).

### 13. Placement: `:platform:logging`

- The file logger adapter (rotating files, 14-day/5 MB retention, repeat aggregation, uncaught-crash handler) lives in a new Level A Android module **`:platform:logging`** (component `C06`, role `platform-adapter`, allowed dependency `:core:common` — the same pattern as `:platform:keystore`), wired by **both** `:app-store` and `:app-full`.
- It does **not** live in `:app-store`: `:app-full` needs the same logging and `:app-store` stays a thin composition root.
- The module is created by the C06 adapter task ([T06.10](../tasks/C06/T06.10-platform-file-logger-adapter-and-retention.md)), not by [T01.15](../tasks/C01/T01.15-write-adr-0008-error-logging-foundation.md) or [T01.16](../tasks/C01/T01.16-logger-port-and-log-record.md); this PR only adds the catalog row in [architecture 2.2/2.4](../architecture.md#22-module-catalog-kmp-vs-android).
- *Amendment (2026-12-13, owner-approved):* wiring is sequenced — [T06.10](../tasks/C06/T06.10-platform-file-logger-adapter-and-retention.md) wires `:app-store` in EP01 PR4.5, and [T11.12](../tasks/C11/T11.12-app-full-scaffold-and-level-b-wiring.md) wires `:app-full` when that app exists ([journal D97](../journal.md)).

### Trace-id propagation options table (Decision 3)

| | Option A — explicit parameter (chosen) | Option B — coroutine context element |
| --- | --- | --- |
| Mechanism | Entry point creates `TraceId`, passes it down; log calls include it in `LogRecord` | `TraceIdElement : CoroutineContext.Element`; entry point wraps operation in `withContext(...)`; log calls read current context |
| Dependencies | None — `:core:common` stays at zero dependencies | Adds `kotlinx-coroutines-core` to `:core:common` → D48 owner approval + `gradle/verification-metadata.xml` change; propagates transitively |
| Visibility | Greppable, review-visible, deterministic; works in any context (suspend, plain functions, threads, crash handler) | Implicit; only works inside coroutines — crash handler and non-suspend callbacks need an explicit fallback anyway |
| Cost | Parameter threading noise; a new call site can forget it (mitigation: ids only at entry points, `log` requires the id, review + tests) | Zero signature churn; automatic propagation across coroutine hierarchies |
| Fit | Matches `:core:common` pure types/ports character (ADR 0007) and the `T01.12` port pattern | Better ergonomics only with universal coroutine coverage — never true (crash path) |

## Consequences

- **Positive:** full stack traces reconstructable per operation via one `trace_id`; privacy by construction (fixed fields, no free-text message, pre-redacted cause chain); deterministic JVM tests for types, validation, and redaction; `:core:common` stays at zero dependencies.
- **Negative:** explicit `trace_id` threading adds parameter noise (mitigated: ids only at entry points, `log` requires the id); redacted cause messages cost debuggability (offset by event codes, error types, and stack frames); rotation/aggregation logic must be proven against the size cap in the adapter task ([T06.10](../tasks/C06/T06.10-platform-file-logger-adapter-and-retention.md)).

## Rejected Alternatives

- **External crash service:** contradicts local-first storage and the Lethal Trifecta ([threat model](../security/threat-model.md)) — log data would leave the device.
- **SQLite log table:** puts high-churn append-only log traffic into the health-data database and mixes logs with diary storage; rotating files keep logs separate and cheap.
- **Free-text message field:** a message slot is a leak vector by construction (callers would interpolate values, health data, or tokens).
- **Logging full cause messages (D93):** `DomainError.cause` messages can contain health data; only exception types and frames survive redaction.
- **Option B (coroutine context element):** see Decision 3 — adds a dependency to `:core:common` and never covers the crash path.
