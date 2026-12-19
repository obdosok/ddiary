# ADR 0010: NFC Smart Pen Reading (clean protocol implementation, tap reader, per-app NFC routing)

## Status

Accepted (2026-12-19)

## Based on research

- [Research 0007](../research/0007-novopen-nfc-protocol-and-licensing.md) — NovoPen 6 / Echo Plus NFC protocol, licences, Android NFC constraints.

## Context

- Level A must read NovoPen 6 / Echo Plus dose logs in `store` and `full` ([spec 3.1.2](../spec.md#312-reading-smart-insulin-pens-via-nfc-level-a-mandatory-feature)). There is no public specification; the open implementations (xDrip+ OpenNov, Juggluco, the owner's companion) are GPL-3.0 or derived from it, and the Apache-2.0 `nvplib` has unclear provenance (research 0007).
- The repository has no licence; Level A must stay free of GPL so the store edition keeps every licence option ([research 0002](../research/0002-store-editions-mdr.md)).
- Architecture 3.3 lists the pen as a `PushSource` (a reactive flow). A pen read is not a stream: the user taps the pen to the phone while ddiary is on screen, Android hands one `Tag` to the app, and one session of a few seconds returns the whole log or fails.
- `:app-full` will also read the Libre 2 sensor by NFC (`:cgm-direct`, Level F), and Android gives an activity one reader-mode callback.
- ADR 0007 forbids speculative transport modules: generic NFC code is shared only when two protocols actually share it.

## Decision

### 1. Clean implementation in ddiary

- `:platform:nfc-pen` implements the protocol in ddiary from the protocol description in research 0007 (owner decision, [D199](../journal.md)). Developer agents get that description and the task, never xDrip+, Juggluco, `nvplib` or the companion's code.
- Test vectors are synthetic byte sequences built from the described structures (made-up serials and doses). A capture from the owner's real pen may be used locally for acceptance and is never committed.
- No new dependency: Android's `android.nfc` platform API only.

### 2. A tap reader, not a `PushSource`

- `:platform:nfc-pen` exposes `PenTagReader` with `canRead(tag)` (the tag offers `IsoDep`) and `read(tag): PenReadResult`, a blocking call run off the main thread by the caller: `Read(PenScan)` (model, serial, the pen's dose entries as `:core:domain` `PenDoseReading`s with their instants already mapped from the pen's relative clock to the phone's clock) or a typed failure (`TagLost`, `NotAPen`, `Unsupported`, `Malformed`).
- The session is bounded: at most a fixed number of turns and segments, bounded entry counts, fixed per-command timeouts; anything not understood is rejected, never guessed.
- `PushSource` stays unintroduced until a real stream (xDrip+ broadcast or the Libre BLE service) needs it; architecture 3.3 is updated to name the pen a tap reader.
- `:diary` turns a `PenScan` into insulin records through `PenScanImporter.importPenScan` in `:diary`, which shares the insulin write rules and `InsulinRepository.importBatch` with `InsulinEntryService`, so insulin keeps one write path (ADR 0007 amendment, [D213](../journal.md)); `:platform:nfc-pen` depends only on `:core:domain` and `:core:common`, as its catalog row already says.

### 3. One reader-mode switch per app

- Each app owns one NFC reader-mode switch in a per-feature shell file: enabled while the main activity is resumed, disabled on pause, with `FLAG_READER_SKIP_NDEF_CHECK` (the pen's NDEF file is a live channel) and the union of the technologies its readers need.
- The switch routes every tag to the first registered reader whose `canRead` is true: `:app-store` registers the pen reader; `:app-full` registers the Libre reader of `:cgm-direct` (when that epic adds it, NFC-V) and the pen reader. Readers never enable reader mode themselves; a screen that needs exclusive NFC (for example Libre activation) asks the shell switch, it does not install a second callback.
- No NFC intent filters (no tap-to-launch, no app chooser against the companion or vendor apps); the manifest declares `android.permission.NFC` and `android.hardware.nfc` as not required, once per app.

## Consequences

- **Positive:** Level A stays GPL-free; no dependency; the pen reader is unit-testable as pure byte logic plus a thin `IsoDep` transport; pen and Libre share one routing point without a shared module; nothing reads NFC when ddiary is not on screen.
- **Negative:** about 800–1,000 lines of protocol code to write and maintain; firmware variants unknown to the open projects may fail until seen; the user must open ddiary before tapping the pen.
- **Follow-ups:** tap-to-launch with the app closed is deferred ([D200](../journal.md)); other pen makers plug in as more `PenTagReader` implementations behind the same result type.

## Rejected Alternatives

- **Port the companion's or xDrip+'s code (GPL-3.0):** fastest, but makes `:app-store` GPL-3.0.
- **`nvplib` dependency (Apache-2.0):** small effort, but its provenance relative to OpenNov is not stated, it has one maintainer, and it is a new dependency group (D132).
- **Novo Nordisk partner SDK:** available only to companies with regulated solutions (research 0007).
- **`PushSource` flow for the pen:** models a stream that does not exist and hides the per-tap success or failure the UI must show.
- **A shared `:platform:nfc` routing module:** the pen and the Libre reader share only Android's tag object; a module would be the speculative transport ADR 0007 rejects.
