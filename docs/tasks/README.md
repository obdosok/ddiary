# Tasks

One file per task, grouped by architectural **component** under `docs/tasks/`. Components (`C01`–`C11`) are defined in [docs/architecture.md Section 2.4](../architecture.md#24-components-and-module-mapping); delivery order and epic-to-task membership live in [docs/epics.md](../epics.md). Task status lives **only** in the task file, never in `docs/epics.md`.

## Layout

`docs/tasks/<component>/<task-id>-<slug>.md`

Example: `docs/tasks/C02/T02.12-suppress-ban-and-task-files.md`

The task ID prefix is the task's **primary component** (like a Jira project key: `T03.2` is task 2 of component `C03`). Task IDs are permanent and never change.

## Template

```markdown
# <task-id>: <Short imperative title>

- **Status:** open | ready | blocked | in progress | done | won't fix
- **Components:** [C02](../../architecture.md#24-components-and-module-mapping) *(primary first; list every component touched)*
- **Epic:** [EP01](../../epics.md#ep01--walking-skeleton) | none
- **Uses concepts:** [T01.6](../C01/T01.6-composite-meal-and-portion-scaling.md) *(optional; concept-owning tasks from [docs/specs/0001-core-domain.md](../../specs/0001-core-domain.md#domain-concepts))*
- **Related:** other tasks, journal entries, or spec/ADR/module-spec sections (or `none`)

## Description

What this task delivers and any scope boundaries.

## Done when

- Verifiable acceptance condition.
- `node scripts/check.js` passes.

## History

- YYYY-MM-DD: created (ready | blocked)
- YYYY-MM-DD: status -> done (PR #N)
```

### `Epic:` Values
- **`[EPxx](../../epics.md#...)`** — the vertical feature epic this task belongs to.
- **`none`** — intentionally outside any epic: bugs, tech debt, harness/process work, or small single-component improvements (see post-epic rules in [docs/epics.md](../epics.md#epic-rules--lifecycle)).

*(All legacy `unassigned` tasks were triaged in `T02.16`; new tasks must always specify an epic link or `none`.)*

### Labels
Labels are the fixed journal tags from [docs/journal.md](../journal.md): `[process]`, `[editions]`, `[storage]`, `[domain]`, `[ingestion]`, `[insulin]`, `[meals-ai]`, `[forecast]`, `[alerts]`, `[analytics]`.

## Status & Definition of Ready

- **`ready`** — an agent can pick up and run this task autonomously. A task is `ready` only when **all** of the following hold:
  1. It has a verifiable `Done when` (a test, build check, or deterministic verification).
  2. Its functional spec section (`docs/spec.md`) and module spec (`docs/specs/`) exist.
  3. It has no unresolved open questions affecting its scope or behavior.
  4. Every new external dependency or plugin the task needs is approved by the owner ([AGENTS.md](../../AGENTS.md#development--security-rules)).
  5. All upstream task dependencies are `done` or `ready` ahead of it.
  6. If the task belongs to a feature epic, the owner has approved the epic's task breakdown ([docs/epics.md](../epics.md#epic-rules--lifecycle)).
  7. If the task builds a UI screen or user flow, its screen spec under [docs/specs/ui/](../specs/ui/README.md) exists and has been approved by the owner.
- **`blocked`** — the task cannot start yet because it waits on at least one blocker. `Related` **must** link every blocker explicitly: a journal `[idea]` or `[decided]` entry (`docs/journal.md`), a [docs/spec.md Section 10](../spec.md#10-open-questions-for-the-next-iteration) question, a [docs/architecture.md Section 7](../architecture.md#7-open-questions) question, a research item (`docs/research/`), a Proposed ADR, or an upstream blocked task.
- **`open`** — untriaged legacy task not yet evaluated against the Definition of Ready.
- **`in progress`** — actively being implemented on a branch. Tasks stay `in progress` at agent hand-off until a PR exists.
- **`done`** — implemented, verified (`node scripts/check.js`), and set to `done` by the owner after the PR exists, with a `History` line referencing the PR (`#<number>` or PR URL; enforced by `scripts/docs-check.js`).
- **`won't fix`** — intentionally closed without implementing; reason recorded in `History`.

## Task Slicing and Component Rules

- **Vertical slicing by default:** Inside an epic, a task is the thinnest verifiable slice of the feature that fits one PR, even if it touches several components (for example, "log an insulin dose manually and see it in the list": minimal domain, table, use-case, and screen).
- **When to split per component:** Split out a component-only task only when that part is large and self-contained (a schema with migrations, a pen protocol parser, the chart, a source adapter) or has heavy component-specific checks.
- **No code "for later":** Every task's result must be verifiable on completion and used by the same or the very next task.
- **PR size & architecture boundaries:** Keep the PR within the size limit (`node scripts/pr-size.js`; split if it would grow too large). Multiple small, tightly related tasks may share one branch and one PR when explicitly selected together by the owner, as long as each task keeps its own commit carrying its task ID and the combined PR stays within the size limit. Architecture and edition dependency rules in [docs/architecture.md](../architecture.md) still apply in code regardless of how a task is sliced.
- **Multi-component rules:** List every touched component in `Components:` with the primary component first (matching the task ID prefix). The planner and reviewer apply the rules — including any nested module `AGENTS.md` ([docs/architecture.md Section 2.4](../architecture.md#24-components-and-module-mapping)) — of **every** listed component.

## Rules

- **Never delete task files.** Task IDs are permanent.
- **Closing without implementing:** If a task is not worth doing, set `Status: won't fix`, record the reason in `History`, and keep the file.
- **Follow-ups & post-epic work:** Do not reopen a completed task or a `done` epic. A related follow-up is a new task linked under `Related` (with `Epic: none` for a small single-component change or a bug in a delivered feature, or a new epic if it spans multiple components and needs phone acceptance).
- **History & commits:** `History` holds dated one-line entries (`created`, status changes, scope changes). Commit messages **must** include the task ID (e.g., `(T02.12)`), so commits for any task can be found with `git log --grep <task id>`.
- **Concept dependencies (`Uses concepts:`):** Optional metadata line listing concept-owning task IDs from [docs/specs/0001-core-domain.md](../specs/0001-core-domain.md#domain-concepts). `scripts/docs-check.js` fails when a task is `in progress` or `done` while any listed owning task is not `done`, unless `## History` contains an `owner-approved exception` line.
