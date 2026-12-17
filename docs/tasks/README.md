# Tasks

One file per task under `docs/tasks/<component>/<task-id>-<slug>.md` (e.g., `docs/tasks/C02/T02.12-suppress-ban-and-task-files.md`).
- Components (`C01`–`C11`): [docs/architecture.md Section 2.4](../architecture.md#24-components-and-module-mapping).
- Delivery order & epic membership: [docs/epics.md](../epics.md). Task status lives **only** in the task file.
- Task ID prefix = primary component (`T03.2` = task 2 of `C03`). IDs are permanent; **never delete task files** (use `Status: won't fix` + reason in `History`).
- Labels: fixed tags in [docs/journal.md](../journal.md).

## Template

```markdown
# <task-id>: <Short imperative title>

- **Status:** open | ready | blocked | in progress | done | won't fix
- **Components:** [C02](../../architecture.md#24-components-and-module-mapping) *(primary first; list every component touched)*
- **Epic:** [EP01](../../epics.md#ep01--walking-skeleton) | none
- **Uses concepts:** [T01.6](../C01/T01.6-composite-meal-and-portion-scaling.md) *(optional; concept-owning tasks from [docs/specs/0001-core-domain.md](../../specs/0001-core-domain.md#domain-concepts))*
- **Related:** other tasks, journal entries, or spec/ADR/module-spec sections (or `none`)
- **Risk:** R0 | R1 | R2 | R3 *(set at planning; picks the models, [agent-loop skill](../../../.claude/skills/agent-loop/SKILL.md#1-roles-and-when-to-escalate))*
- **Size:** S | M | L *(expected at planning: S up to 150, M up to 500, L up to 1000 lines of main code and docs, tests excluded; the actual lines go into `History` at done, [D156](../journal.md))*

## Description

What this task delivers and any scope boundaries.

## Done when

- Verifiable acceptance condition.
- `node scripts/check.js` passes *(proved by CI; the pre-push hook checks the touched modules; developers run only the touched modules' tests, [D144](../journal.md), [D163](../journal.md))*.

## History

- YYYY-MM-DD: created (ready | blocked)
- YYYY-MM-DD: status -> done (PR #N, N main lines)
```

- `Epic:` is either a link to `[EPxx](../../epics.md#...)` or `none` (bugs, tech debt, harness/process work, small single-component work; see [docs/epics.md](../epics.md#epic-rules--lifecycle)).

## Status & Definition of Ready

- **`ready`** — an agent can run this autonomously. Requires **all** of:
  1. Verifiable `Done when`.
  2. Functional spec (`docs/spec.md`) and module spec (`docs/specs/`) exist.
  3. No unresolved open questions affecting scope/behavior.
  4. Owner-approved external dependencies/plugins ([AGENTS.md](../../AGENTS.md#development--security-rules)).
  5. Upstream task dependencies are `done` or `ready`.
  6. For epic tasks, owner approved the epic breakdown ([docs/epics.md](../epics.md#epic-rules--lifecycle)).
  7. For UI screens/flows, owner-approved screen spec under [docs/specs/ui/](../specs/ui/README.md), and the screen is in an owner-approved version of the [UI prototype](../specs/ui/prototype/README.md) (the task names the version).
- **`blocked`** — waiting on blockers; `Related` must link every blocker explicitly (journal entry, spec Section 10 / architecture Section 7 open question, `docs/research/`, Proposed ADR, or upstream task).
- **`open`** — untriaged legacy task.
- **`in progress`** — active on a branch; stays `in progress` at agent hand-off until a PR exists.
- **`done`** — set by owner after PR exists with a PR reference in `## History`.
- **`won't fix`** — closed without implementing; reason in `## History`.

## Task Slicing and Component Rules

- **Vertical slicing by default:** thinnest verifiable slice fitting one PR, even across components. Split per component only when large/self-contained (schema + migrations, protocol parser, chart, source adapter) or heavy component checks.
- **No code "for later":** every task's output is verified on completion and used by the same or next task.
- **Sizing & multi-component:** follow the one-task-per-PR sizing rule in [planning-and-task-breakdown](../../.claude/skills/planning-and-task-breakdown/SKILL.md) and `node scripts/pr-size.js`. List every touched component in `Components:` (primary first); apply every listed component's nested `AGENTS.md`.
- **Follow-ups:** never reopen a `done` task or epic; file a new task linked in `Related`.
- **Commits:** every commit message must include the task ID (e.g., `(T02.12)`).
