# Research 0001: Local Storage — Room KMP vs. SQLDelight *(R5)*

## Question
Should `ddiary` use Room KMP (Room 3.x) or SQLDelight 2.x for local-first SQLite persistence across KMP (`commonMain` / `jvmTest`) and Android?

## Date
2026-12-08

## Sources
- [Room 3 Release Notes (Android Developers)](https://developer.android.com/jetpack/androidx/releases/room3)
- [Room 3.0: Modernizing Room (Android Developers Blog)](https://android-developers.googleblog.com/2026/03/room-30-modernizing-room.html)
- [SQLDelight Releases (GitHub)](https://www.github.com/cashapp/sqldelight/releases)
- [Zetetic Discuss: Support for Room 3.0 (SQLCipher)](https://discuss.zetetic.net/t/support-for-room-3-0/7183)

## Findings

### Ecosystem State (December 2026)
- **Room 3.0** is stable as of 2026 (latest stable: `3.0.3`, released `2026-09-09`). Designed KMP-first (Android, iOS, JVM, JS/Wasm) with a new package and Maven group. Requires KSP and Kotlin codegen only; DAOs are `suspend`/`Flow` only (blocking calls disallowed); requires `SQLiteDriver` (`BundledSQLiteDriver` on JVM). Room 2.x is in maintenance.
- **SQLDelight 2.x** is actively maintained (latest per secondary source: `2.4.1`, October 2026). SQL-first workflow: `.sq` files generate type-safe Kotlin APIs. Longest track record in KMP.
- **Encryption:** Neither library encrypts SQLite itself; SQLCipher operates at the driver layer. Room 3 gained SQLCipher support in `sqlcipher-android` `4.18.0` via `SQLiteDriver` (the legacy `SupportOpenHelperFactory` does not work). SQLDelight achieves encryption by swapping the SQLite driver.

### Comparison for `ddiary`

| Criterion | Room 3 | SQLDelight 2 |
| :--- | :--- | :--- |
| JVM tests (`jvmTest`) | Yes, in-memory via `BundledSQLiteDriver` | Yes, `JdbcSqliteDriver` in-memory, very fast |
| Migrations | Auto-migrations + exported JSON schema verification | Manual `.sqm` files + `verifyMigrations` Gradle task |
| Analytical time-series queries (windows, TIR/AGP aggregates, 3-day ranges) | Possible via `@Query` / `@RawQuery`, embedded in annotations | Natural: SQL is the source of truth with type-safe generated results |
| Build complexity | Requires KSP (adds KSP + KMP + Kotlin 2.3 integration surface) | Gradle plugin only; no KSP |
| Android ecosystem (Paging, Flow, docs) | Stronger, official Google library | Good, fewer Android-specific examples |
| Encryption | `sqlcipher-android` 4.18+ (recent; needs verification) | Via SQLite driver |
| Maturity risk | Room 3 stable ~3 months; recent patches for transactions and coroutine cancellation | Mature |
| AI coding agent ergonomics | Agents frequently mix up Room 2 and Room 3 (new package/APIs) | Stable API for many years |

### Recommendation
Choose **SQLDelight 2.x**:
1. Core `ddiary` workloads are time-series analytics (rolling windows, aggregates, TIR/AGP, deduplication), where SQL-first is clearer and easier to verify.
2. Avoiding KSP keeps KMP builds simpler and `jvmTest` faster for the automated verification loop.
3. Explicit `.sq` schemas and `.sqm` migrations serve as clean, reviewable artifacts for stream-ready tables (`updated_at`, `deleted_at`).
4. Avoids Room 3's early-major maturity risk and Room 2 vs. Room 3 API confusion for AI agents.

## Confidence and caveats
- **Manual migrations:** SQLDelight requires writing `.sqm` files by hand; mitigate by wiring `verifyMigrations` into the verification script.
- **Version verification:** SQLDelight `2.4.1` was reported via a secondary source; verify the exact latest `2.4.x` version and its compatibility with Kotlin `2.3.0` in a short spike before implementing `:core:data`.
- **Alternative viability:** Room 3 has no blocking defect if official Android tooling and auto-migrations were prioritized instead.

## Used by
- [ADR 0003: Local-First Storage with SQLDelight and Separate Databases per Level](../adr/0003-storage.md)
- [docs/architecture.md Section 4](../architecture.md#4-storage-principles-sqldelight--sqlite)
