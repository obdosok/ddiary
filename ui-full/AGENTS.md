# ui-full/AGENTS.md — `:ui-full` component rules

Component-specific guidance for the `full`-only Android/Compose UI module. It adds to [AGENTS.md](../AGENTS.md) and never contradicts it; the root file stays the law. See [ADR 0002](../docs/adr/0002-store-and-full-editions.md), the [ADR 0004 amendment](../docs/adr/0004-shared-level-a-ui-and-localization.md), and [architecture 2.2](../docs/architecture.md#22-module-catalog-kmp-vs-android).

## Strict `full`-only boundary

- `:ui-full` holds Level B and Level F UI only: Level B/F stat tiles, range colours, the What-if control, Analytics, and `full` Settings sections. Level A screens and building blocks stay in `:ui-core`.
- `:app-store` must never depend on `:ui-full`, directly or transitively; `:app-full` is its only app consumer. `checkModuleDependencies` and the `:arch-test` edition rule fail if `:app-store` reaches it.
- Project dependencies are only those permitted by the [architecture 2.2 catalog row](../docs/architecture.md#22-module-catalog-kmp-vs-android): `:ui-core`, Level B and Level F modules (none exist yet), `:core:domain`, and `:core:common`.
- Reach Level B/F data only through those modules' public use-cases and ports; never query `:core:data`, SQLDelight, database drivers, or platform/ingestion adapters.
- No screens exist yet; the first content arrives with the EP03 Level B basics. Do not add placeholder code "for later".

## UI rules

- Follow the [ui-core component rules](../ui-core/AGENTS.md) for unidirectional data flow, localization (`en` and `ru` string resources for every user-facing string), unit formatting through `DisplayUnit`, accessibility (48 dp targets, content descriptions, dynamic font scaling, never color alone), and the Level B/F safety boundary ([AGENTS.md](../AGENTS.md#hard-domain--safety-rules-t1d)).
- Inject use-cases and ports (`Clock`, `IdGenerator`, `Logger`, `DisplayUnit`, `LocalDateTimeConverter`); no service locator, `GlobalScope`, `System.currentTimeMillis()`, `TimeZone.getDefault()`, or Android `Context`/`Resources` in a state holder.
- Log failures only through the `Logger` port with fixed event codes and `RedactedError`; never log glucose values, doses, meal text, times, or other health data.
- Extension slots exposed by `:ui-core` accept Level A render data only; `:ui-full` composes the `full` content around them and never feeds Level B/F types back into `:ui-core`.

## Verification and review

- `node scripts/check.js` must pass, including `checkModuleDependencies`, `:arch-test`, `detektAll`, and unit tests. The relevant Android tasks are `:ui-full:testDebugUnitTest` and `:ui-full:assembleDebug`.
- A new module dependency or a dependency on a new Level B/F module requires its catalog row and owner approval in the task first.
