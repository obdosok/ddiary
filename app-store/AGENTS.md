# app-store/AGENTS.md — `:app-store` component rules

Component-specific guidance for the `store` edition Android app. It adds to [AGENTS.md](../AGENTS.md) and never contradicts it; the root file stays the law. See [architecture 2.2/2.3](../docs/architecture.md#22-module-catalog-kmp-vs-android) and [ADR 0002](../docs/adr/0002-store-and-full-editions.md).

## Thin composition root only

- `:app-store` wires Level A modules into the Android app. It owns no domain math, no SQL or SQLDelight queries, no ingestion protocols, no LLM policy, and no business rules.
- Wiring contract: it composes `:ui-core` with `:diary` use-cases/ports and constructs the Level A implementations needed for wiring (`:core:data` adapters, `:core:common` ports, platform adapters). It never queries `:core:data` itself and passes only `:diary` ports into `:ui-core`.
- UI lives in `:ui-core`; use-cases and ports live in `:diary`; T1D types live in `:core:domain`.
- Screens, ViewModels, and formatting are not implemented here. The app shell may compose `:ui-core` screens once they exist, otherwise it stays an empty shell.
- If a change needs real behavior, the behavior belongs in its owning module; only the wiring changes here.

## Strict Level A edition boundary

- Zero direct **and transitive** dependencies on Level B (`:insights`) or Level F (`:data-f`, `:model`, `:forecast`, `:calibration`, `:cgm-direct`) modules. Every dependency must be permitted by the [architecture 2.2 catalog](../docs/architecture.md#22-module-catalog-kmp-vs-android).
- Zero app-declared Level B/F permissions in `AndroidManifest.xml`. The edition fitness check (`checkModuleDependencies`, [T02.2](../docs/tasks/C02/T02.2-gradle-edition-boundary-fitness-check.md)) and the `:arch-test` manifest test must stay green.
- No runtime flags (`FeatureCapabilities`) to hide `full` features in `store`; an absent feature is a build-time absence, not a runtime switch.
- A new dependency or permission requires owner approval in the task before it is added.

## Manifest and security hygiene

- No cleartext traffic (`android:usesCleartextTraffic` must be absent or `false`); the only app-declared exported components are the single launcher activity and at most one app-widget receiver (its only intent filter is `android.appwidget.action.APPWIDGET_UPDATE` and it carries `android.appwidget.provider` meta-data); every `service` is `android:exported="false"` and declares `android:foregroundServiceType` (`specialUse` only). Merged AndroidX plumbing (e.g. `ProfileInstallReceiver`) is not app code and is reviewed rather than owned here.
- App-declared permissions are limited to `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `POST_NOTIFICATIONS`, `NFC` and `SCHEDULE_EXACT_ALARM`; any other permission fails the `:arch-test` manifest check. Never add one "for later": add it only in the task that first needs it.
- Health data, doses, glucose values, pen reads, API keys, and tokens are never logged; all logging goes through the `Logger` port ([ADR 0008](../docs/adr/0008-error-logging-foundation.md)).
- Keep `android:allowBackup="false"` until the diary backup/export decision ([journal D95](../docs/journal.md)) lands.
- Code comments: follow the root rule — only a non-obvious "why" with a spec/ADR link; never restate code. Reviewers check this explicitly.

## Build and phone acceptance

- `node scripts/check.js` builds `:app-store:assembleDebug`; the APK lands in `app-store/build/outputs/apk/debug/`. Never skip the APK step or weaken the check.
- Before hand-off, confirm `:arch-test` and `checkModuleDependencies` cover `:app-store`, then install the APK on the owner's phone and run the acceptance scenario from [EP01](../docs/epics.md#ep01--walking-skeleton).
