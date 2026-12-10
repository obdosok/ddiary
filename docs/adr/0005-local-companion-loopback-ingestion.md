# ADR 0005: Local Companion Loopback Ingestion (`:ingest:local-events`)

## Status

Proposed (2026-12-10)

## Based on research

none

## Context

For `EP03` ([docs/epics.md](../epics.md#ep03--real-data--3-day-chart)), `ddiary` needs its first real source of glucose, insulin, and meal history on the owner's phone. The owner already runs a separate local companion app on the same phone that exposes a read-only, cursor-based journal over loopback HTTP (`GET http://127.0.0.1:29863/api/v1/events?after=<seq>&limit=500`, [local-events-api-v1.md](../specs/local-events-api-v1.md)).

This introduces two architectural questions:

1. **Module placement and edition boundary:** Where does the consumer adapter live, and how does it feed glucose, insulin, and meal revisions and deletions into `:core:data` without violating Level A / `store` edition rules ([ADR 0002](0002-store-and-full-editions.md)) or the single write path ([ADR 0003](0003-storage.md))?
2. **Loopback cleartext HTTP trust boundary:** Android blocks cleartext HTTP by default on modern API levels, and the local companion endpoint is unauthenticated loopback (`127.0.0.1` / `::1`). Allowing cleartext globally or silently resetting sync state when `source_id` changes would weaken transport security and allow another local process on the same port to silently replace or inject diary history.

## Decision

1. **New Level A KMP module `:ingest:local-events` (Component `C06`):**
   - Depends only on `:core:domain` (plus owner-approved Ktor client and `kotlinx-serialization`, [journal D52](../journal.md)), so it stays strictly Level A (`store` + `full`), runs fast JVM contract tests with `ktor-client-mock`, and never writes to SQLite directly.
   - Implements `PullSource` over `GET http://127.0.0.1:29863/api/v1/events` and routes all glucose, insulin, and meal events (including revisions and deletions) through `:core:data`'s single write path (`IngestionWritePipeline`).
   - Fills `EventTime.utcOffsetSeconds` for UTC-only API timestamps via a dedicated `LocalOffsetResolver` port in `:core:domain` (not a method on `Clock`), backed by the device timezone's historical offset at `occurred_at` on Android and a deterministic fake in JVM tests.
2. **Loopback-only cleartext HTTP on Android:**
   - `:app-store` (and `:app-full`) configure Android Network Security Config with `cleartextTrafficPermitted="false"` globally and an explicit domain exception **only** for `127.0.0.1` and `::1`. All remote endpoints (LLM providers, Nightscout, Open Food Facts) remain strictly HTTPS with full TLS certificate and hostname verification.
3. **Source pinning for unauthenticated loopback:**
   - On the first successful sync, `:core:data` persists both the cursor (`next_after`) and the pinned `source_id` returned by the companion API.
   - **If `source_id` changes on a later sync:** sync **stops immediately** and surfaces a `"new source installation"` state requiring explicit user confirmation before resetting the cursor to `0` and importing from the new installation. The adapter **never** resets the cursor silently on a `source_id` change.
   - **If the endpoint returns HTTP `410` (journal pruned):** because HTTP `410` error bodies do not include `source_id`, the adapter probes `after=0` and verifies `response.source_id == pinned_source_id` **before** resetting the persisted cursor or writing any events. When `source_id` matches, it restarts from `after=0` automatically, because `(source, external_id)` uniqueness and `higher revision wins` make re-import idempotent; if `source_id` differs, it halts and surfaces `"new source installation"` without mutating cursor state.
   - On `400`, `500`, `503`, malformed JSON, or connection failure, the cursor and pinned `source_id` are never mutated and no synthetic values (such as `glucose = 0`) are created.
4. **EP03 sync trigger vs. background polling:**
   - `EP03` triggers sync on app resume and manual refresh. Background polling policy stays part of architecture open question 7.2 (`T02.19`).

## Consequences

### Positive
- Delivers real glucose, insulin, and meal history in `EP03` using a pure Level A KMP module with deterministic JVM `ktor-client-mock` contract tests.
- Preserves strict transport security for all remote traffic while permitting local loopback HTTP narrowly (`127.0.0.1` / `::1` only).
- Source pinning prevents silent data replacement or spoofing if another local process binds port `29863` or if the companion app is reinstalled.
- Keeps `Clock` focused on "current time" while `LocalOffsetResolver` cleanly models historical timezone offset lookup for retroactive UTC timestamps.

### Negative
- Requires a small Android Network Security Config XML in `:app-store` (and `:app-full`) and a user confirmation flow in the UI for the rare "new source installation" event.
- Because the API omits local UTC offsets, historical offsets inferred from the phone's current timezone may differ from the original offset if the user traveled across timezones before syncing.

## Rejected Alternatives

- **Enable cleartext HTTP globally (`usesCleartextTraffic="true"`):** Weakens transport security for every remote integration (LLM, Nightscout, Open Food Facts) and violates defense in depth.
- **Silent cursor reset on `source_id` change:** Allows an unintended reinstall or another local app on port `29863` to silently reset ingestion state and merge or overwrite history without user awareness.
- **Put the client inside `:app-store` or an Android-only module:** Couples contract parsing and cursor logic to Android, preventing fast JVM `ktor-client-mock` tests and future reuse on iOS.
- **Add `offsetAt(utcEpochMs)` onto `Clock`:** Mixes "current time" with historical timezone-database lookup in one port interface; a separate `LocalOffsetResolver` keeps both ports single-purpose.
