---
name: agent-loop
description: Orchestrates a multi-agent loop involving planning, development, and review sub-agents to implement features test-first with high standards compliance and hand off a verified branch to the owner.
metadata:
   version: 1.3.0
---

# Multi-Agent Iteration Loop

This skill coordinates three independent subagents (`planning`, `development`, and `review`) in a continuous loop to deliver spec-compliant, standard-abiding features and hand off a verified feature branch to the owner. Never push or open a PR; the `pull-request` skill is used only when the owner explicitly asks for it.

```mermaid
graph TD
    Start["Owner Request & Selected Task ID(s)<br/>(default: 1 task)"] --> Plan["1. Planning Subagent<br/>(planning-and-task-breakdown)"]
    Plan --> ProposePlan["Propose task files in docs/tasks/<component>/,<br/>links in docs/epics.md, docs/specs/ & docs/adr/"]
    ProposePlan --> ApprPlan{"Owner Approval?"}
    ApprPlan -- No --> Plan
    ApprPlan -- Yes --> Dev["2. Development Subagent<br/>(test-driven-development + refactoring)<br/><i>Spawn fresh context per selected task</i>"]
    Dev --> ImpTask["1st task: branch + separate docs(...) commit;<br/>then TDD commit with task status/History & check.js"]
    ImpTask --> Rev["3. Review Subagent<br/>(code-review)"]
    Rev --> Check{"Any Findings?"}
    Check -- "Yes (Fix with same dev context via send_message)" --> Dev
    Check -- "No (Approved)" --> CheckMore{"More Owner-Selected<br/>Tasks Remaining?"}
    CheckMore -- "Yes (Spawn new dev agent with fresh context)" --> Dev
    CheckMore -- No --> Handoff["4. Owner Hand-off<br/>(branch, commits, check.js, pr-size.js, PR draft)"]
    Handoff --> Done["Done - Ready for Owner Push"]
```

## Coordinator Constraints & Disciplines

> [!IMPORTANT]
> **Strict Pure Orchestration**:
> 1. **Zero Task-Related Actions**: The orchestrator MUST NOT read codebase files, search or grep code, explore project architecture, or inspect git diffs. All exploration, reading, implementation, testing, and reviewing belong strictly to subagents.
> 2. **Zero Code Changes**: The orchestrator MUST NOT write code, create source files, edit application logic, or run execution commands *(bookkeeping exception: the orchestrator updates `docs/STATUS.md` at each phase transition and at owner hand-off, and updates `docs/journal.md` at owner hand-off with the run's owner decisions, new ideas, and resolved entry statuses)*.
> 3. **Pass Raw Task Context Directly**: Pass user requests, specs, and file paths directly to the subagents without pre-reading, summarizing, or distilling them.
> 4. **Force Skill Loading (No Instruction Inlining)**: The orchestrator MUST NOT summarize, fragment, or paraphrase skill instructions in subagent prompts. Instead, the orchestrator MUST explicitly instruct each subagent to read and execute its designated skill (`SKILL.md`).
> 5. **Subagent Context Lifecycle (Isolation vs Continuity)**:
>    - **New Task = Fresh Subagent**: For each owner-selected task ID in the run (default: one task), ALWAYS spawn a new development subagent via `invoke_subagent`. Never reuse a development agent across different tasks to avoid context pollution and token bloat.
>    - **Review Remediation = Same Agent Context**: If the review reports findings, ALWAYS message the same development subagent instance via `send_message` using its `conversationId`. Do not spawn a new agent for post-review fixes.

## Workflow Execution Steps

### 1. Planning Phase
- **Action**: Spawn the `planning` subagent using `invoke_subagent`. Pass the owner's raw feature request/specification and selected task ID(s) (default: one task) verbatim.
- **Skill Mandate**: Force the subagent to load and follow [planning-and-task-breakdown](../planning-and-task-breakdown/SKILL.md).
- **Subagent Prompt Directive**:
  ```text
  You are the Planning Subagent for agent-loop.
  MANDATORY: Your very first step is to read and strictly execute the skill at `.claude/skills/planning-and-task-breakdown/SKILL.md` (or skill `planning-and-task-breakdown`).
  Do NOT rely on abbreviated instructions or skip reading the skill.
  Explore the codebase, analyze requirements for the owner-selected task ID(s), read any nested `AGENTS.md` in every component folder the task touches (`docs/architecture.md` Section 2.4), and check `docs/journal.md` for `[idea]` and `[decided]` entries matching the task's tags (`grep "\[idea\]\|\[decided\]" docs/journal.md`); if one could change the task, raise it with the owner instead of planning around it. Before proposing any new public type or concept, check the `## Domain Concepts` registry in `docs/specs/0001-core-domain.md` and search `docs/tasks/`, `docs/specs/`, and `:core:domain` for an existing type or task covering the same concept (e.g., by noun: `Meal`, `Component`, `Unit`, `Food`). A vertical slice may touch several components, but it adds to each component only what that component owns per the registry; concepts owned by another task are reused, waited for (listed in `Uses concepts:`), or raised with the owner. Propose edits to the single sources of truth:
  1. `docs/tasks/<component>/<task-id>-<slug>.md` (one file per task following `docs/tasks/README.md`, with `Status`, `Components:` primary first, `Epic:`, Definition of Ready, and `History`) and one-line links in `docs/epics.md` (no status checkboxes in `docs/epics.md`; tasks of an epic become `ready` only after owner approves the epic breakdown)
  2. `docs/specs/NNNN-<module>.md` (module/feature design)
  3. A new ADR in `docs/adr/` with status `Proposed (YYYY-MM-DD)` if any architectural decision is needed (never hide an architectural decision inside a plan; an agent-proposed ADR stays `Proposed` until the owner accepts it)
  4. A **Placement table** (mandatory — a plan without it is not ready): one row per new or moved public type, module, port, or adapter -> target module & package -> `## Domain Concepts` registry concept (or `"none"`) -> owning task.
  Enforce **one task per PR**: if the plan is estimated above **~800 changed lines** whole-branch total (excluding `gradle/verification-metadata.xml`), split it at planning time rather than after implementation (`node scripts/pr-size.js` keeps the per-commit warning at 400 lines and reports a separate whole-branch total against the ~800-line task/PR target; advisory, not a CI gate).
  When a task changes `docs/spec.md`, `docs/architecture.md`, or an ADR, explicitly list in the plan what lower levels (module specs, epics, tasks) must be updated. Never apply an `[idea]` journal entry to specs/architecture/ADRs/tasks, and never set `[decided]` in `docs/journal.md` (only the owner sets `[decided]`).
  Return the proposed tasks/epics/spec/ADR summary **and Placement table** to the coordinator for owner approval before any development starts.

  <USER_REQUEST>
  {RAW_USER_REQUEST_OR_SPEC}
  </USER_REQUEST>
  ```
- **Handoff**: Present the proposed `docs/tasks/`, `docs/epics.md`, `docs/specs/NNNN-<module>.md`, any `docs/adr/` edits, and the **Placement table** to the owner for explicit approval before starting implementation (a plan without a Placement table is not ready).

### 2. Development Phase (Task Implementation)
- **Action**: The run iterates **only** over the owner-selected task ID(s) (default: one task per PR)—never automatically over all open tasks of an epic. One task = one feature branch from `main` = one PR (estimated `<= ~800` changed lines excluding `gradle/verification-metadata.xml`; plans above ~800 lines are split at planning time). Multiple small, tightly related tasks share a PR only when the owner explicitly selects them together and the combined PR stays within the advisory target reported by `node scripts/pr-size.js`.
  - **New Task**: ALWAYS spawn a **brand new** `development` subagent instance using `invoke_subagent` to ensure clean, isolated context for each selected task. Never reuse a development subagent from a previous task.
  - Record the returned `conversationId` for this task.
- **Skill Mandate**: Force the subagent to load and follow [test-driven-development](../test-driven-development/SKILL.md) and [refactoring](../refactoring/SKILL.md).
- **Subagent Prompt Directive**:
  ```text
  You are the Development Subagent for agent-loop.
  MANDATORY: You must execute this task using two designated workspace skills in order. First read their complete SKILL.md files:
  1. `.claude/skills/test-driven-development/SKILL.md` (test-first Red-Green cycle at public boundaries)
  2. `.claude/skills/refactoring/SKILL.md` (cleanup and quality pass)
  Do NOT skip reading these skills. Follow `AGENTS.md` strictly (max 3 fix attempts per failing check, no `--no-verify`).

  Task to implement:
  {CURRENT_TASK_ID_AND_DESCRIPTION}

  References:
  - Epics & delivery order: `docs/epics.md`
  - Task file: `docs/tasks/<component>/<task-id>-<slug>.md` (see `docs/tasks/README.md`)
  - Module/feature spec: `{SPEC_PATH_IN_DOCS_SPECS}`

  Branch, commit, and quality-gate rules:
  - One run = one feature branch from `main` = one PR. If you are the first development subagent of the run, create the branch named after the task (e.g. `feature/t01-4-event-time`; for several selected tasks, name it after the first one). Subsequent tasks in the run continue on that branch.
  - Every commit message MUST include the task ID (e.g., `(T01.4)`) so commits can be found with `git log --grep <task id>`.
  - If there are approved planning edits (`docs/tasks/`, `docs/epics.md`, `docs/specs/`, `docs/adr/`), the first development subagent commits those planning edits alone in a separate `docs(...)` commit BEFORE starting the first TDD commit.
  - Each commit MUST be one coherent, buildable step (test and implementation together, per the TDD rule); keep commits <= 400 lines where possible, and if a commit must exceed 400 lines, include a one-line reason in the commit body. Keep task files at `Status: in progress` with updated `History` at hand-off (the owner sets `Status: done` after the PR exists; never status checkboxes in `docs/epics.md`). Never push.
  - Decision surface: run `node scripts/decision-surface.js` and annotate every listed "Decision candidate" in your report with a spec/ADR/task link or `"implicit"`.
  - Quality gate: commits run only the fast pre-commit hook (`node scripts/check.js --fast`); run the full `node scripts/check.js` before review and ensure it passes (never use `--no-verify`). Where `refactoring/SKILL.md` calls for tools this repo does not have (CRAP score, clone check, mutation runner), state that explicitly in your report and never invent numbers.

  Report a concise summary of changes, commit hash(es), `node scripts/check.js` output, annotated `node scripts/decision-surface.js` candidates, and any unavailable refactoring metrics.
  ```

### 3. Review Phase (Quality Gates)
- **Action**: Spawn a **fresh** `review` subagent (never reusing development context) to review the git diff for the task commit(s).
- **Skill Mandate**: Force the subagent to load and follow [code-review](../code-review/SKILL.md).
- **Subagent Prompt Directive**:
  ```text
  You are the Review Subagent for agent-loop (fresh context).
  MANDATORY: Your very first step is to read and strictly execute the skill at `.claude/skills/code-review/SKILL.md`.
  Audit the current git diff across the 5 axes (Correctness, Readability, Architecture, Security, Performance) against `docs/spec.md`, `docs/architecture.md`, `docs/adr/`, the module spec (`{SPEC_PATH_IN_DOCS_SPECS}`), `docs/epics.md`, the task file under `docs/tasks/<component>/`, and any nested `AGENTS.md` in every component listed in the task's `Components:` field — NOT against the development plan.
  Check that decisions taken in the run are logged in `docs/journal.md` following its entry rules (`[idea]`, `[→ ...]`, `[dropped]` — never `[decided]` set by an agent, and never an `[idea]` silently applied to spec/architecture/ADRs/tasks), and flag any change that contradicts an active journal entry without a superseding entry.
  Check `node scripts/decision-surface.js` output against the developer's annotations: FAIL the review if any decision candidate is unannotated (every candidate must have a spec/ADR/task link or `"implicit"`). Compare the `decision-surface.js` public-type list against the owner-approved **Placement table**: any public type that is missing from the table or placed in a different module/package is a finding that **FAILS** the review until the owner approves the change. Also check every new public type against the `## Domain Concepts` registry in `docs/specs/0001-core-domain.md` and `docs/tasks/` for ownership violations or duplicates of planned concepts, and FAIL the review on any unreported duplicate or out-of-owner placement.
  Check `node scripts/pr-size.js` output: per-commit warning stays at **400 lines** (flag any commit over 400 lines that lacks a one-line reason in its commit body), and whole-branch total is checked against the advisory **~800-line** one-task-per-PR target (excluding `gradle/verification-metadata.xml`; not a CI gate).
  Output your findings categorized under `## Standards` and `## Spec` headers.
  Report whether the review passes with 0 findings or list any actionable findings to remediate.
  ```
- **Evaluate results**:
  - **If there are findings**: Message the **same** `development` subagent instance (using `send_message` with its task `conversationId`) passing the reviewer's findings directly so it remediates within the same development context. Re-run a fresh `review` subagent once the developer has remediated the issues.
  - **If there are 0 findings**: Advance to the next owner-selected task ID in the run (back to Step 2, where a **new** development subagent will be spawned). If all owner-selected tasks for this run are verified (`Status: in progress` with updated `History` in their task files under `docs/tasks/`), proceed to Step 4.

### 4. Owner Hand-off
- **Update Journal**: Append the run's owner-approved outcomes (`[→ ...]`) and new ideas (`[idea]`) to `docs/journal.md` following its intro rules, and update the status of any journal entries the run resolved. Agents may propose `[decided]` in the hand-off summary, but **never** set `[decided]` in `docs/journal.md` (only the owner sets `[decided]`).
- **Action**: Do **not** push or open a PR. Ensure the full `node scripts/check.js` has passed after the final commit (commits run only the fast pre-commit hook; never use `--no-verify`), collect the final verification details, and present a hand-off summary to the owner containing:
  1. Feature branch name
  2. Commit list on the branch
  3. Final `node scripts/check.js` output
  4. `node scripts/pr-size.js` output (advisory, including per-commit sizes)
  5. `node scripts/decision-surface.js` output with developer annotations (spec/ADR/task link or `"implicit"` for every candidate)
  6. Short English PR description draft
  7. **When a task completes an epic:** the built APK path and the epic's manual acceptance scenario from `docs/epics.md`, so the owner can install the APK (`adb install` or copying it to the phone), run the acceptance scenario, and record the result in `docs/epics.md` (`Status: done`) and `docs/journal.md`
- **Explicit opt-in for PR creation**: The [pull-request](../pull-request/SKILL.md) skill is used **only** if the owner explicitly asks to push and open a PR.

## Practice Guidelines

- **Zero Inspection by Coordinator**: The coordinator thread stays clean and minimal. Never load or read application source files in the orchestrator session.
- **Pass Pure Payloads**: Hand off unedited user instructions and artifacts directly to subagents.
- **Strict Skill Enforcement**: Subagents have rich, detailed instructions in their respective skill folders. Force subagents to read their `SKILL.md` instead of inlining summarized versions.
- **Context Boundaries vs. Remediation Continuity**: Enforce fresh subagent context for each new task to eliminate context bloat and hallucination accumulation. Maintain context continuity only during review remediation by messaging the same subagent instance via `send_message`.
- **Update `docs/STATUS.md`**: Update `docs/STATUS.md` at each phase transition (`planning` -> `development` -> `review` -> `owner hand-off`) and at owner hand-off so a fresh orchestrator session can resume immediately.
- **Keep a Log**: Track workflow transitions and reasons in a lightweight orchestrator log.

## Exit Criteria
- All owner-selected task ID(s) for the run remain at `Status: in progress` with updated `History` in their task files under `docs/tasks/<component>/` and are committed on one feature branch from `main` (approved planning edits in a separate `docs(...)` commit first; every commit message contains the task ID). The owner sets `Status: done` (with PR reference in `History`) after the PR exists.
- The `review` agent (fresh context, reviewing against spec/module spec/ADRs/task and the approved Placement table) reports 0 standard violations, 0 unannotated decision-surface candidates, 0 Placement-table mismatches, and 0 spec omissions.
- `node scripts/check.js` passes cleanly (secret scan, hook/script tests, docs check, detekt, all-module KMP JVM tests, decision-surface report).
- `node scripts/pr-size.js` output (including per-commit sizes) and annotated `node scripts/decision-surface.js` output are reported to the owner (advisory; never blocks).
- Owner hand-off is delivered (branch name, commit list, check outputs, per-commit sizes, annotated decision surface, English PR description draft) without pushing.

## Sub-Agent Skill Directory Mapping

| Sub-Agent | Primary Skills | Skill Path |
| :--- | :--- | :--- |
| **Planning Sub-Agent** | `planning-and-task-breakdown` | [planning-and-task-breakdown](../planning-and-task-breakdown/SKILL.md) |
| **Development Sub-Agent** | `test-driven-development`<br/>`refactoring` | [test-driven-development](../test-driven-development/SKILL.md)<br/>[refactoring](../refactoring/SKILL.md) |
| **Review Sub-Agent** | `code-review` | [code-review](../code-review/SKILL.md) |
