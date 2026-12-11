---
name: planning-and-task-breakdown
description: Breaks work into ordered tasks. Use when you have a spec or clear requirements and need to break work into implementable tasks. Use when a task feels too large to start, when you need to estimate scope, or when parallel work is possible.
metadata:
   version: 1.1.0
---

# Planning and Task Breakdown

## Overview

Decompose work into small, verifiable tasks with explicit acceptance criteria. Good task breakdown is the difference between an agent that completes work reliably and one that produces a tangled mess. Every task should be small enough to implement, test, and verify in a single focused session.

## When to Use

- You have a spec and need to break it into implementable units
- A task feels too large or vague to start
- Work needs to be parallelized across multiple agents or sessions
- You need to communicate scope to a human
- The implementation order isn't obvious

**When NOT to use:** Single-file changes with obvious scope, or when the spec already contains well-defined tasks.

## The Planning Process

### Step 1: Enter Plan Mode

Before writing any code, operate in read-only mode:

- Read the spec, relevant codebase sections, and any nested `AGENTS.md` in every component folder the task touches (`docs/architecture.md` Section 2.4).
- Check `docs/journal.md` (`grep "\[idea\]\|\[decided\]" docs/journal.md`) for `[idea]` and `[decided]` entries matching the task's tags; if any entry could change the task, raise it with the owner instead of planning around it. Never apply an `[idea]` entry to specs, architecture, ADRs, epics, or tasks, and never set `[decided]` (only the owner sets `[decided]`).
- **Check registry and backlog before introducing new domain concepts:** consult the `## Domain Concepts` registry in `docs/specs/0001-core-domain.md` and search `docs/tasks/`, `docs/specs/`, and `:core:domain` for an existing type or task covering the same concept (e.g., by noun: `Meal`, `Component`, `Unit`, `Food`). A vertical slice may touch several components, but it adds to each component only what that component owns per the registry; concepts owned by another task are reused, waited for (listed in `Uses concepts:`), or raised with the owner rather than duplicated.
- **Placement table (mandatory for readiness):** every plan **must** include a **Placement table** with one row per new or moved public type, module, port, or adapter: `Type / Module / Port / Adapter | Target module & package | Domain Concepts registry concept (or "none") | Owning task`. The owner approves the Placement table together with the plan before development starts; **a plan without a Placement table is not ready.**
- For epic decomposition: design the epic first (goal, components touched, phone acceptance scenario in `docs/epics.md`), then slice it into tasks using the vertical slicing rule in `docs/tasks/README.md` (thinnest verifiable slice fitting one PR; split per component only when large/self-contained or heavy component-specific checks; no code "for later"). Tasks of an epic become `ready` only after the owner approves the breakdown.
- Evaluate every proposed task against the Definition of Ready in `docs/tasks/README.md` (including owner approval of any new external dependencies) and mark tasks `ready` or `blocked` with explicit blocker links.
- Identify existing patterns and conventions
- Map dependencies between components
- Note risks and unknowns

**Do NOT write code during planning.** Propose updates to the repository's single sources of truth—task files under `docs/tasks/<component>/<task-id>-<slug>.md` (template in `docs/tasks/README.md`), one-line links in `docs/epics.md` (no status checkboxes), `docs/specs/NNNN-<module>.md` (module/feature design), and a new ADR in `docs/adr/` with status `Proposed (YYYY-MM-DD)` for any architectural decision—for owner approval before any development starts.

#### Foundational Thinking
- **Get the data shape right before you write the logic.** Form precedes function; stable data models make business logic clean and straightforward.
- **Do first whatever helps every later phase.** Prioritize foundational models, schemas, and shared types.
- **Concurrency discipline:** If a concurrent writer would matter, do not share state.

#### Redesign From First Principles
- **Do not bolt a new requirement onto the old design.**
- Ask what you would have built if it had been there from the start, think that through, and plan to deliver it in clean, incremental pieces.

#### Build the Lever
- If the work is not obvious at a glance, plan to build the tool that does it.
- Do one unit by hand first, then make the tool match that unit.

### Step 2: Identify the Dependency Graph

Map what depends on what:

```
Database schema
    │
    ├── API models/types
    │       │
    │       ├── API endpoints
    │       │       │
    │       │       └── Frontend API client
    │       │               │
    │       │               └── UI components
    │       │
    │       └── Validation logic
    │
    └── Seed data / migrations
```

Implementation order follows the dependency graph bottom-up: build foundations first.

### Step 3: Slice Vertically

Instead of building all the database, then all the API, then all the UI — build one complete feature path at a time:

**Bad (horizontal slicing):**
```
Task 1: Build entire database schema
Task 2: Build all API endpoints
Task 3: Build all UI components
Task 4: Connect everything
```

**Good (vertical slicing):**
```
Task 1: User can create an account (schema + API + UI for registration)
Task 2: User can log in (auth schema + API + UI for login)
Task 3: User can create a task (task schema + API + UI for creation)
Task 4: User can view task list (query + API + UI for list view)
```

Each vertical slice delivers working, testable functionality.

### Step 4: Write Tasks

Each task follows this structure:

```markdown
## Task [N]: [Short descriptive title]

**Description:** One paragraph explaining what this task accomplishes.

**Acceptance criteria:**
- [ ] [Specific, testable condition]
- [ ] [Specific, testable condition]

**Verification:**
- [ ] Full check passes: `node scripts/check.js`
- [ ] Targeted check (if needed): `./gradlew :module:jvmTest` or `node --test ...`

**Dependencies:** [Task numbers this depends on, or "None"]

**Files likely touched:**
- `src/path/to/file.ts`
- `tests/path/to/test.ts`

**Estimated scope:** [Small: 1-2 files | Medium: 3-5 files | Large: 5+ files]
```

### Step 5: Order and Checkpoint

#### Sequence Work into Verifiable Units
* **Finish one small unit and check it. Then start the next.** Never batch multiple unverified tasks together.
* **Outcome-Oriented Execution:** Aim at the end state you can check. A break in the middle is allowed when you planned it and can undo it.

Arrange tasks so that:

1. Dependencies are satisfied (build foundation first)
2. Each task leaves the system in a working state
3. Verification checkpoints occur after every 2-3 tasks
4. High-risk tasks are early (fail fast)

Add explicit checkpoints:

```markdown
## Checkpoint: After Tasks 1-3
- [ ] All tests pass
- [ ] Application builds without errors
- [ ] Core user flow works end-to-end
- [ ] Review with human before proceeding
```

## Task Sizing Guidelines

| Size | Files | Scope | Example |
|------|-------|-------|---------|
| **XS** | 1 | Single function or config change | Add a validation rule |
| **S** | 1-2 | One component or endpoint | Add a new API endpoint |
| **M** | 3-5 | One feature slice | User registration flow |
| **L** | 5-8 | Multi-component feature | Search with filtering and pagination |
| **XL** | 8+ | **Too large — break it down further** | — |

If a task is L or larger, it should be broken into smaller tasks. An agent performs best on S and M tasks.

**One task per PR & ~800-line planning split gate (per-commit warning stays at 400 lines):**
- **One task per PR.**
- If the estimated whole-branch/PR diff for a plan exceeds **~800 changed lines** (excluding generated files such as `gradle/verification-metadata.xml` and lockfiles), the plan **must be split at planning time**, not after implementation.
- Individual commits keep the **400-line** advisory warning (`node scripts/pr-size.js` reports per-commit warnings against 400 lines and a separate whole-branch total against the ~800-line task/PR target; advisory, not a CI gate).
- An intentionally oversize task (> ~800 lines) requires explicit owner approval recorded in the task's `History` before development begins.

**When to break a task down further:**
- It would take more than one focused session (roughly 2+ hours of agent work)
- You cannot describe the acceptance criteria in 3 or fewer bullet points
- It touches two or more independent subsystems (e.g., auth and billing)
- You find yourself writing "and" in the task title (a sign it is two tasks)

## Output Files (Single Source of Truth)

Do **not** create `tasks/plan.md` or `tasks/todo.md`. Propose edits to these canonical repository files and wait for owner approval before any development begins:

- **Individual task files & status:** `docs/tasks/<component>/<task-id>-<slug>.md` — one file per task following `docs/tasks/README.md` (`Status`, `Components:` primary first, `Epic:`, `Related`, `Description`, `Done when`, `History`). The task ID prefix is the primary component and never changes. Task status lives **only** in the task file; task files are never deleted (`won't fix` if dropped); commit messages must include the task ID.
- **Epic delivery order & task links:** `docs/epics.md` — add one-line links to the task files under the selected feature epic (never status checkboxes). The owner selects tasks to run by task ID; tasks of an epic become `ready` only after the owner approves the epic's breakdown.
- **Module/feature design:** `docs/specs/NNNN-<module>.md` — specify public types, behavior, invariants, constraints, and out-of-scope items.
- **Architectural decisions:** `docs/adr/NNNN-<decision>.md` with `## Status` set to `Proposed (YYYY-MM-DD)` — record every architectural decision as an ADR; never hide architectural decisions silently inside a plan or task list.

## Module Spec Template (`docs/specs/NNNN-<module>.md`)

```markdown
# Module Spec: `:<module>` — [Short Title]

Level [A/B/F] module. See [docs/spec.md](../spec.md) and [docs/architecture.md](../architecture.md).

## Why
- [Problem and constraints]

## Public Types & Entrypoints
- [Types, functions, ports]

## Behavior & Invariants
1. [Testable rule]
2. [Testable rule]

## Constraints
- [Safety, determinism, edition boundaries]

## Out of Scope
- [Explicitly excluded items]
```

### Epic Task Entries (`docs/epics.md`)

Link to each task file without duplicating status:

```markdown
### Tasks
- [T01.4](tasks/C01/T01.4-add-event-time.md): Add `EventTime` (UTC epoch ms + UTC offset seconds).
- [T01.5](tasks/C01/T01.5-add-source-id.md): Add `SourceId` value type with known-source constants.
```

## Parallelization Opportunities

When multiple agents or sessions are available:

- **Safe to parallelize:** Independent feature slices, tests for already-implemented features, documentation
- **Must be sequential:** Database migrations, shared state changes, dependency chains
- **Needs coordination:** Features that share an API contract (define the contract first, then parallelize)

## Common Rationalizations

| Rationalization | Reality |
|---|---|
| "I'll figure it out as I go" | That's how you end up with a tangled mess and rework. 10 minutes of planning saves hours. |
| "The tasks are obvious" | Write them down anyway. Explicit tasks surface hidden dependencies and forgotten edge cases. |
| "Planning is overhead" | Planning is the task. Implementation without a plan is just typing. |
| "I can hold it all in my head" | Context windows are finite. Written plans survive session boundaries and compaction. |

## Red Flags

- Starting implementation without a written task list
- Tasks that say "implement the feature" without acceptance criteria
- No verification steps in the plan
- All tasks are XL-sized
- No checkpoints between tasks
- Dependency order isn't considered

## Verification

Before starting implementation, confirm:

- [ ] Every planned task has a task file under `docs/tasks/<component>/<task-id>-<slug>.md` with `Status`, `Components:`, `Epic:`, `Done when`, and `History`, and (if part of an epic) a one-line link (no checkbox) in `docs/epics.md`
- [ ] Nested `AGENTS.md` files for every touched component (`docs/architecture.md` Section 2.4) have been read and applied
- [ ] Module/feature design lives in `docs/specs/NNNN-<module>.md`
- [ ] Any architectural decision has a `Proposed` ADR in `docs/adr/`
- [ ] Every proposed new public type/concept has been checked against the `## Domain Concepts` registry in `docs/specs/0001-core-domain.md`, `docs/tasks/`, `docs/specs/`, and `:core:domain` (vertical slices add to each component only what it owns per the registry; concepts owned by another task are reused, listed in `Uses concepts:`, or raised with the owner)
- [ ] The plan includes a **Placement table** (one row per new or moved public type, module, port, or adapter -> target module/package -> Domain Concepts registry concept or `"none"` -> owning task); without it the plan is not ready
- [ ] Scope is one task per PR and estimated at `<= ~800` changed lines (excluding `gradle/verification-metadata.xml`), or split at planning time
- [ ] Every task has a verification step (`node scripts/check.js`)
- [ ] Task dependencies are identified and ordered correctly
- [ ] No task touches more than ~5 files
- [ ] The owner has reviewed and approved the proposed edits before development starts

## See Also

Acceptance criteria are per-task and answer "did we build the right thing?". They sit on top of the project-wide Definition of Done, the standing bar every task clears before it counts as done. See `references/definition-of-done.md`.