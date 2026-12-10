# Tasks

One file per task, grouped by epic under `docs/tasks/`. Delivery order and epic metadata live in [docs/epics.md](../epics.md); task status lives **only** in the task file, never in `docs/epics.md`.

## Layout

`docs/tasks/<epic>/<task-id>-<slug>.md`

Example: `docs/tasks/E02/T02.12-suppress-ban-and-task-files.md`

## Template

```markdown
# <task-id>: <Short imperative title>

- **Status:** open | ready | blocked | in progress | done | won't fix
- **Epic:** [E02](../../epics.md#e02--harness-v2-module-static-analysis--docs-fitness)
- **Related:** other tasks, journal entries, or spec/ADR/module-spec sections (or `none`)

## Description

What this task delivers and any scope boundaries.

## Done when

- Verifiable acceptance condition.
- `node scripts/check.js` passes.

## History

- YYYY-MM-DD: created (ready | blocked)
- YYYY-MM-DD: status -> done
```

## Status & Definition of Ready

- **`ready`** — an agent can pick up and run this task autonomously. A task is `ready` only when **all** of the following hold:
  1. It has a verifiable `Done when` (a test, build check, or deterministic verification).
  2. Its functional spec section (`docs/spec.md`) and module spec (`docs/specs/`) exist.
  3. It has no unresolved open questions affecting its scope or behavior.
  4. Every new external dependency or plugin the task needs is approved by the owner ([AGENTS.md](../../AGENTS.md#development--security-rules)).
  5. All upstream task dependencies are `done` or `ready` ahead of it.
- **`blocked`** — the task cannot start yet because it waits on at least one blocker. `Related` **must** link every blocker explicitly: a journal `[idea]` or `[decided]` entry (`docs/journal.md`), a [docs/spec.md Section 10](../spec.md#10-open-questions-for-the-next-iteration) question, a [docs/architecture.md Section 7](../architecture.md#7-open-questions) question, a research item (`docs/research/`), a Proposed ADR, or an upstream blocked task.
- **`open`** — untriaged legacy task not yet evaluated against the Definition of Ready.
- **`in progress`** — actively being implemented on a branch.
- **`done`** — implemented, verified (`node scripts/check.js`), and recorded in `History`.
- **`won't fix`** — intentionally closed without implementing; reason recorded in `History`.

## Rules

- **Never delete task files.** Task IDs are permanent.
- **Closing without implementing:** If a task is not worth doing, set `Status: won't fix`, record the reason in `History`, and keep the file.
- **Follow-ups:** A related follow-up is a new task linked under `Related` — do not reopen a completed task for unrelated follow-up work.
- **History & commits:** `History` holds dated one-line entries (`created`, status changes, scope changes). Commit messages **must** include the task ID (e.g., `(T02.12)`), so commits for any task can be found with `git log --grep <task id>`.
