# Tasks

One file per task, grouped by epic under `docs/tasks/`. Delivery order and epic metadata live in [docs/epics.md](../epics.md); task status lives **only** in the task file, never in `docs/epics.md`.

## Layout

`docs/tasks/<epic>/<task-id>-<slug>.md`

Example: `docs/tasks/E02/T02.12-suppress-ban-and-task-files.md`

## Template

```markdown
# <task-id>: <Short imperative title>

- **Status:** open | in progress | done | won't fix
- **Epic:** [E02](../../epics.md#e02--harness-v2-module-static-analysis--docs-fitness)
- **Related:** other tasks, journal entries, or spec/ADR/module-spec sections (or `none`)

## Description

What this task delivers and any scope boundaries.

## Done when

- Verifiable acceptance condition.
- `node scripts/check.js` passes.

## History

- YYYY-MM-DD: created (open)
- YYYY-MM-DD: status -> done
```

## Rules

- **Never delete task files.** Task IDs are permanent.
- **Closing without implementing:** If a task is not worth doing, set `Status: won't fix`, record the reason in `History`, and keep the file.
- **Follow-ups:** A related follow-up is a new task linked under `Related` — do not reopen a completed task for unrelated follow-up work.
- **History & commits:** `History` holds dated one-line entries (`created`, status changes, scope changes). Commit messages **must** include the task ID (e.g., `(T02.12)`), so commits for any task can be found with `git log --grep <task id>`.
