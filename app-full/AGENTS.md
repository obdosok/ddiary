# app-full/AGENTS.md — `:app-full` component rules

Component-specific guidance for the `full` edition Android app, the owner's daily build from EP02a. It adds to [AGENTS.md](../AGENTS.md) and never contradicts it; the root file stays the law. See [architecture 2.2/2.3](../docs/architecture.md#22-module-catalog-kmp-vs-android), [ADR 0002](../docs/adr/0002-store-and-full-editions.md), and the [ADR 0004 amendment](../docs/adr/0004-shared-level-a-ui-and-localization.md).

## Thin composition root only

- `:app-full` wires Level A, Level B, and Level F modules into the `full` edition Android app. It owns no domain math, no SQL or SQLDelight queries, no ingestion protocols, no LLM policy, and no business rules.
- Wiring contract: it composes `:ui-core` and `:ui-full` with `:diary` (and Level B/F) use-cases/ports and constructs the implementations needed for wiring (`:core:data` and Level B/F adapters, `:core:common` ports, platform adapters). It never queries `:core:data` itself and passes only use-case ports into UI modules.
- UI lives in `:ui-core` (Level A) and `:ui-full` (Level B/F); use-cases and ports live in `:diary` and the Level B/F modules; T1D types live in `:core:domain`.
- Screens, ViewModels, and formatting are not implemented here. The app shell may compose `:ui-core` screens (and later `:ui-full` content); only the wiring changes here.
- If a change needs real behavior, the behavior belongs in its owning module; only the wiring changes here.
- If `:app-store` and `:app-full` need the same construction code, note it for the shell tasks (T11.28) rather than adding a shared wiring module silently.

## Edition boundary

- `:app-full` may depend on Level A, Level B, and Level F modules only as permitted by the [architecture 2.2 catalog](../docs/architecture.md#22-module-catalog-kmp-vs-android). It depends on `:ui-full`, which `:app-store` must never reference.
- Level B/F permissions required by a `full`-only feature are added only in the task that first needs them; no runtime flags hide Level B/F code in `:app-store`.
- A new dependency or permission requires owner approval in the task before it is added.

## Manifest and security hygiene

- No cleartext traffic (`android:usesCleartextTraffic` must be absent or `false`); the only app-declared exported components are the single launcher activity and at most one app-widget receiver (its only intent filter is `android.appwidget.action.APPWIDGET_UPDATE` and it carries `android.appwidget.provider` meta-data); every `service` is `android:exported="false"` and declares `android:foregroundServiceType`. Merged AndroidX plumbing is reviewed rather than owned here.
- App-declared permissions are limited to `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `POST_NOTIFICATIONS`, `NFC`, `USE_EXACT_ALARM`, and for Direct CGM `BLUETOOTH_CONNECT`, `BLUETOOTH` (up to API 30) and `FOREGROUND_SERVICE_CONNECTED_DEVICE` ([ADR 0011](../docs/adr/0011-direct-libre2-reading-with-oop2.md)); any other permission fails the `:arch-test` manifest check. Never add one "for later": add it only in the task that first needs it.
- The `:arch-test` manifest fitness test and `checkModuleDependencies` must stay green.
- Health data, doses, glucose values, pen reads, API keys, and tokens are never logged; all logging goes through the `Logger` port ([ADR 0008](../docs/adr/0008-error-logging-foundation.md)).
- Keep `android:allowBackup="false"` until the diary backup/export decision ([journal D95](../docs/journal.md)) lands.
- Code comments: follow the root rule — only a non-obvious "why" with a spec/ADR link; never restate code. Reviewers check this explicitly.

## Build and phone acceptance

- `node scripts/check.js` builds `:app-full:assembleDebug`; the APK lands in `app-full/build/outputs/apk/debug/`. Never skip the APK step or weaken the check.
- Before hand-off, confirm `:arch-test` and `checkModuleDependencies` cover `:app-full`, then install the APK on the owner's phone and run the acceptance scenario from [EP02a](../docs/epics.md#ep02a--app-shell--diary).
