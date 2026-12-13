# core/data/AGENTS.md — `:core:data` component rules

Component-specific guidance for the Level A SQLDelight persistence adapter. It adds to [AGENTS.md](../../AGENTS.md) and never contradicts it; the root file stays the law. See [docs/specs/0003-core-data.md](../../docs/specs/0003-core-data.md), [ADR 0003](../../docs/adr/0003-storage.md), and [ADR 0007](../../docs/adr/0007-layered-adapters-and-per-entity-entry-services.md).

## Persistence adapter only

- `:core:data` implements `:diary` repository ports behind SQLDelight: schema, migrations, dedup/upsert, and query mapping. Validation, plausibility classification, and provenance stamping stay in `:diary` entry services ([ADR 0007](../../docs/adr/0007-layered-adapters-and-per-entity-entry-services.md)).
- Only composition roots (`:app-store`, `:app-full`) construct this module's types ([architecture 6](../../docs/architecture.md#6-ui-and-verification-strategy)). Never expose generated query or row types outside this module; the generated database handle is the only SQLDelight type a composition root may construct (a dedicated factory arrives in `T03.13`).
- Level A tables only. Level F data (sensor sessions, calibration points, model snapshots) belongs to `:data-f` ([ADR 0003](../../docs/adr/0003-storage.md)).

## Stream-ready columns on every table

Every event table carries, without exception:
- `id TEXT PRIMARY KEY NOT NULL` — client UUID string from `IdGenerator`;
- `timestamp_utc_ms INTEGER NOT NULL` plus `utc_offset_sec INTEGER NOT NULL` — an `EventTime`, never a rendered local time;
- `source TEXT NOT NULL` (`SourceId.value`) plus `external_id TEXT`, with a partial unique index on `(source, external_id)` where `external_id IS NOT NULL`;
- `source_revision INTEGER` for revision-aware sources;
- `updated_at_ms INTEGER NOT NULL`;
- `deleted_at_ms INTEGER` soft delete (`NULL` means active).

## Schema versioning and migrations

- The current schema lives in `.sq` files (`CREATE TABLE`/indexes plus queries), version 1.
- A committed snapshot in `src/commonMain/sqldelight/databases/<version>.db` is the verification baseline; SQLDelight names a migration by the version it upgrades from, so the first upgrade adds `1.sqm`.
- Every schema change updates the `.sq` schema, adds the next `.sqm`, regenerates the snapshot with `generateCommonMainLevelADatabaseSchema`, and must pass `verifyMigrations`; `node scripts/check.js` runs `verifySqlDelightMigration`.
- Never edit a released migration or snapshot, and never weaken or skip the migration check.
- Do not switch to `deriveSchemaFromMigrations`: SQLDelight 2.4.1 registers no migration-verification task in that mode, so the gate would silently pass (journal D100).

## Single write path and query contract

- Nothing writes tables directly: writes reach this module only through `:diary` entry services and repository ports. This module never classifies, validates, or fabricates values (no `glucose = 0` fallback).
- Writes run in a transaction. Standard queries exclude `IMPLAUSIBLE` and soft-deleted rows; audit queries keep both; ordering is part of the `:diary` port contract.
- Dedup, revision-aware upsert, and soft-delete semantics belong to [T03.4](../../docs/tasks/C03/T03.4-single-write-path-and-plausibility-filtering.md); until it lands, do not invent them.

## Tests and operating rules

- JVM tests use an in-memory `JdbcSqliteDriver` (`JdbcSqliteDriver.IN_MEMORY`) and never touch device storage, the network, or the system clock.
- The repository adapter takes its I/O dispatcher as a constructor parameter and uses it for both writes and observations (tests inject a test dispatcher); never hard-code `Dispatchers.*`.
- No health-data logging and no raw logging: failures surface as exceptions or typed domain errors from `:diary`, and logs go through the `Logger` port ([ADR 0008](../../docs/adr/0008-error-logging-foundation.md)).
- No Android imports in `commonMain`/`jvmMain`; the Android driver factory is `T03.13` work and lives in `androidMain` only.
