---
name: agent-loop
description: Orchestrates a multi-agent loop involving planning, development, and review sub-agents to implement features test-first with high standards compliance and hand a verified branch to the lead, who pushes it and opens the PR.
metadata:
   version: 1.5.0
---

# Multi-Agent Iteration Loop

Coordinates three independent subagents (`planning`, `development`, `review`) to deliver spec-compliant features and hands a verified feature branch to the lead, who pushes it and opens the PR (D108). The `development` subagent never pushes or opens a PR; `pull-request` is the lead's step, not the loop's.

```mermaid
graph TD
    Start["Owner Request & Selected Task ID(s)"] --> Plan["1. Planning Subagent<br/>(planning-and-task-breakdown)"]
    Plan --> ApprPlan{"Owner Approval?"}
    ApprPlan -- No --> Plan
    ApprPlan -- Yes --> Dev["2. Development Subagent<br/>(TDD + refactoring; fresh per task)"]
    Dev --> Rev["3. Review Subagent<br/>(code-review; fresh context)"]
    Rev --> Check{"Findings?"}
    Check -- "Yes (send_message same dev)" --> Dev
    Check -- "No" --> More{"More Tasks?"}
    More -- "Yes (new dev)" --> Dev
    More -- No --> Handoff["4. Lead Hand-off<br/>(integrity check, push, open PR)"]
```

## Coordinator Constraints (Strict Pure Orchestration)

1. **Zero Task-Related Inspection During the Loop:** never read codebase files, search/grep code, explore architecture, or inspect git diffs while planning and developing; the lead's own review of the finished branch (step 4) is the exception (D108).
2. **Zero Code Changes:** never edit source files or run build/test commands *(bookkeeping exception: update `docs/STATUS.md` at each phase transition and `docs/journal.md` at lead hand-off; the lead runs `node scripts/check.js` on the finished branch as part of the step 4 review)*.
3. **Pass Raw Context:** pass user requests, task IDs, and file paths verbatim without summarizing.
4. **Force Skill Loading (No Inlining):** never restate skill rules in subagent prompts; instruct each subagent to read and execute its `SKILL.md`.
5. **Context Lifecycle:**
   - **New Task = Fresh Subagent:** spawn a new `development` subagent via `invoke_subagent` for each owner-selected task ID.
   - **Review Fixes = Same Subagent:** message the same `development` subagent via `send_message` with its `conversationId`.

## Execution Steps

### 1. Planning Phase
Spawn `planning` via `invoke_subagent` with raw user request and selected task ID(s). Wait for owner approval of the plan and Placement table before Step 2.

```text
You are the Planning Subagent for agent-loop.
MANDATORY: First read and execute `.claude/skills/planning-and-task-breakdown/SKILL.md` (plus the targeted reading set in `AGENTS.md` and `docs/tasks/README.md`).
Return the proposed edits (`docs/tasks/`, `docs/epics.md`, `docs/specs/`, `docs/adr/`) and mandatory Placement table for owner approval. Do not write code.

<USER_REQUEST>
{RAW_USER_REQUEST_OR_SPEC}
</USER_REQUEST>
```

### 2. Development Phase
Iterate **only** over owner-selected task ID(s) (default: one task per PR). Spawn a fresh `development` subagent per task and record its `conversationId`.

```text
You are the Development Subagent for agent-loop.
MANDATORY: First read and execute in order:
1. `.claude/skills/test-driven-development/SKILL.md`
2. `.claude/skills/refactoring/SKILL.md`
Follow `AGENTS.md` and `docs/tasks/README.md` strictly.

Task: {CURRENT_TASK_ID_AND_DESCRIPTION}
References (targeted reading set per `AGENTS.md`):
- Task file: `docs/tasks/<component>/<task-id>-<slug>.md` (read its `Related:` links for spec/architecture/ADR sections)
- Its epic section in `docs/epics.md`, `docs/architecture.md` 2.2 Module Catalog, `docs/specs/0001-core-domain.md` `## Domain Concepts`, and `{SPEC_PATH_IN_DOCS_SPECS}`

Loop-specific git & reporting rules:
- Work only in your own clone of the repository, never in the owner's checkout or a git worktree (D108). One run = one feature branch from `main` (first dev creates `feature/<task-id>-<slug>`; later tasks stay on it). Never push, open a PR, or merge.
- If there are approved planning edits, commit them alone in a `docs(...)` commit before the first TDD commit.
- Every commit message includes the task ID (e.g., `(T01.4)`), is buildable (test + impl together), and stays <= 400 lines (or includes a one-line reason in the commit body).
- Keep task files at `Status: in progress` with updated `History` (owner sets `done` after PR exists).
- Run `node scripts/check.js`.

Report: concise change summary, commit hash(es), and `node scripts/check.js` output.
```

### 3. Review Phase
Spawn a **fresh** `review` subagent to audit the git diff.

```text
You are the Review Subagent for agent-loop (fresh context).
MANDATORY: First read and execute `.claude/skills/code-review/SKILL.md` (plus the targeted reading set in `AGENTS.md` and any nested `AGENTS.md` for every component in the task's `Components:`).
Audit the git diff against the task file, its epic section, `{SPEC_PATH_IN_DOCS_SPECS}`, the `Related:` spec/architecture/ADR sections, tag-filtered `docs/journal.md` inbox entries, and the owner-approved Placement table — NOT against the development plan.
Output findings under `## Standards` and `## Spec` headers; report 0 findings to pass or actionable findings to remediate.
```

- **Findings > 0:** `send_message` findings to the same `development` `conversationId`, then run a fresh `review`.
- **Findings = 0:** advance to the next selected task (Step 2, fresh `development` subagent) or proceed to Step 4.

### 4. Lead Hand-off (D108)
1. Verify repository integrity after the development run: no leaked `core.bare`/`user`/other local config, expected commit authors, and one feature branch; treat the developer report as a claim, not proof.
2. Update `docs/STATUS.md` and append owner-approved outcomes (`[→ ...]`) / new `[idea]` entries to `docs/journal.md` (never set `[decided]`).
3. Confirm `node scripts/check.js` passed after the final commit, then push the branch and open the PR with `gh` (D108).
4. Present hand-off summary:
   - Feature branch name & commit list
   - Final `node scripts/check.js` output
   - `node scripts/pr-size.js` output (whole-branch and per-commit sizes)
   - Short English PR description draft
   - If completing an epic: built APK path and phone acceptance scenario from `docs/epics.md`

## Sub-Agent Skill Mapping

| Sub-Agent | Primary Skills |
| :--- | :--- |
| **Planning** | [planning-and-task-breakdown](../planning-and-task-breakdown/SKILL.md) |
| **Development** | [test-driven-development](../test-driven-development/SKILL.md), [refactoring](../refactoring/SKILL.md) |
| **Review** | [code-review](../code-review/SKILL.md) |
