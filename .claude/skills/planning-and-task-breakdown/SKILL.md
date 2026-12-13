---
name: planning-and-task-breakdown
description: Breaks work into ordered tasks. Use when you have a spec or clear requirements and need to break work into implementable tasks. Use when a task feels too large to start, when you need to estimate scope, or when parallel work is possible.
metadata:
   version: 1.3.0
---

# Planning and Task Breakdown (ddiary)

Decompose specs and epics into small, vertically sliced, verifiable tasks in read-only mode before any code is written.

*Upstream source: imported in commit `d32e6ae` (`git show d32e6ae:.claude/skills/planning-and-task-breakdown/SKILL.md`); see also [references/definition-of-done.md](references/definition-of-done.md).*

## Planning Process (Read-Only — Do Not Write Code)

1. **Read targeted context (per `AGENTS.md`):** read `AGENTS.md`, `docs/STATUS.md`, the task file, its epic section in `docs/epics.md`, [docs/architecture.md 2.2](../../../docs/architecture.md#22-module-catalog-kmp-vs-android), [docs/specs/0001-core-domain.md `## Domain Concepts`](../../../docs/specs/0001-core-domain.md#domain-concepts), [docs/tasks/README.md](../../../docs/tasks/README.md), and any nested `AGENTS.md` in touched component folders ([docs/architecture.md 2.4](../../../docs/architecture.md#24-components-and-module-mapping)). Read `docs/spec.md`, the rest of `docs/architecture.md`, and ADRs **only by the sections linked in the task's `Related:` field**.
2. **Check journal inbox:** run `grep "\[idea\]\|\[decided\]" docs/journal.md` filtered to the task's tags; raise any entry that could affect the task with the owner instead of planning around it. Follow the `[idea]`/`[decided]` rules in [docs/journal.md](../../../docs/journal.md).
3. **Check domain-concept ownership:** before proposing any new public type or concept, check `## Domain Concepts` in [docs/specs/0001-core-domain.md](../../../docs/specs/0001-core-domain.md#domain-concepts) and search `docs/tasks/`, `docs/specs/`, and `:core:domain`. A vertical slice adds to each component only what it owns per the registry; concepts owned by another task are reused, listed in `Uses concepts:`, or raised with the owner (enforced by `:arch-test` `DomainConceptRegistryTest` and `scripts/docs-check.js`).
4. **Slice & size (one task per PR):**
   - Follow vertical slicing and Definition of Ready in [docs/tasks/README.md](../../../docs/tasks/README.md#task-slicing-and-component-rules).
   - **One task per PR** (multiple small tasks share a PR only when explicitly selected together by the owner).
   - **D107 size gates (~500 target, 1000 hard limit):** plan each PR at about **500 changed lines** (excluding `gradle/verification-metadata.xml` and lockfiles) and split the plan at planning time when the estimate clearly exceeds that. **1000 changed lines** is the hard whole-branch limit — above it stop and propose a split, and below it no owner oversize exception is needed or offered. Individual commits keep the **400-line** advisory warning (`node scripts/pr-size.js`).
   - Prefer S/M tasks (~1–5 files, verifiable in one session); order bottom-up along dependencies, high-risk items first.
5. **Top-down doc impact:** when a task changes `docs/spec.md`, `docs/architecture.md`, or an ADR, explicitly list every lower-level doc (`docs/specs/`, `docs/epics.md`, `docs/tasks/`) that must be updated.
6. **Mandatory Placement table:** every plan **must** include a Placement table (a plan without it is not ready):
   `| Type / Module / Port / Adapter | Target module & package | Domain Concepts registry concept (or "none") | Owning task |`
7. **Mandatory Design check** (a plan without it is not ready; one line each):
   (a) Second consumer: for each new type or port, name another feature (current or in `docs/epics.md`) that would need it; if any, it does not belong in a feature or adapter module.
   (b) Layer: each type's module; it imports only downward per the Module Catalog.
   (c) Domain vs technical: T1D concept -> `:core:domain` subpackage; technical -> `:core:common`; provider/IO -> adapter module.
   (d) Names say what the type is, in domain terms.
   (e) Pattern: "Follows: Txx.y" or "sets the pattern for <area>".
8. **Owner approval:** return proposed doc edits, the Placement table, and the Design check for explicit owner approval before development starts.

## Output Files (Single Source of Truth)

Never create `tasks/plan.md` or `tasks/todo.md`. Propose edits only to canonical repository files:

- **Task files & status:** `docs/tasks/<component>/<task-id>-<slug>.md` (template and rules in [docs/tasks/README.md](../../../docs/tasks/README.md)).
- **Epic links & order:** [docs/epics.md](../../../docs/epics.md) (one-line task links, no status checkboxes; epic tasks become `ready` only after owner approves the breakdown).
- **Module/feature design:** `docs/specs/NNNN-<module>.md` (template below).
- **Architectural decisions:** `docs/adr/NNNN-<decision>.md` with `## Status` = `Proposed (YYYY-MM-DD)` (enforced by `scripts/docs-check.js`). Never hide an architectural decision inside a plan.

### Module Spec Template (`docs/specs/NNNN-<module>.md`)

```markdown
# Module Spec: `:<module>` — [Short Title]

Level [A/B/F] module. See [docs/spec.md](../spec.md) and [docs/architecture.md](../architecture.md).

## Why
- [Problem and constraints]

## Public Types & Entrypoints
- [Types, functions, ports]

## Behavior & Invariants
1. [Testable rule]

## Constraints
- [Safety, determinism, edition boundaries]

## Out of Scope
- [Explicitly excluded items]
```
