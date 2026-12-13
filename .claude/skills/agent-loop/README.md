# Multi-Agent Iteration Loop (`agent-loop`)

A multi-agent coordination skill for **ddiary** that orchestrates three dedicated AI subagents—**Planning**, **Development**, and **Review**—in a continuous, test-driven iteration loop and hands a verified feature branch to the lead, who pushes it and opens the PR (D108). The development subagent never pushes, opens a PR, or merges.

---

## Overview & Core Philosophy

### Philosophy: Strict Separation of Concerns & Pure Orchestration
The fundamental principles of `agent-loop` are **role isolation** and **pure orchestration**:
- **The Coordinator Agent**: Acts strictly as the project manager and workflow orchestrator.
  - **Zero Task-Related Actions**: The coordinator **MUST NOT** read codebase files, search or grep code, explore project architecture, or inspect git diffs. All reading, implementation, testing, and reviewing are delegated strictly to subagents.
  - **Zero Code Changes**: The coordinator **MUST NOT** write code, create source files, or edit application logic.
  - **Force Skill Loading (No Instruction Inlining)**: The coordinator **MUST NOT** summarize, fragment, or paraphrase skill instructions in subagent prompts. Instead, it explicitly instructs each subagent to read and execute its designated skill (`SKILL.md`).
  - **Subagent Context Lifecycle**: Enforces strict context isolation between tasks and continuity within task fixes: spawns a fresh subagent for each new task via `invoke_subagent`, and reuses the same subagent via `send_message` for post-review fixes.
- **The Subagents**: Specialized agents spawned for distinct phases of the software development lifecycle (SDLC), required to load and operate under dedicated workspace skill playbooks (`planning-and-task-breakdown`, `test-driven-development`, `refactoring`, and `code-review`).

By enforcing strict boundaries, the loop eliminates common single-agent failure modes—such as skipping unit tests, rationalizing sloppy implementations, or handing off unverified branches without quality audits.

### When to Use
- **Feature Development**: Converting a specification or epic in `docs/epics.md` into verified, test-first commits.
- **Complex Refactoring**: Multi-step codebase refactorings requiring incremental verification at each step.
- **Structured Multi-Task Execution**: Delivering ordered tasks on a single feature branch ready for owner review and push.

---

## Workflow & Architecture

The skill manages a closed-loop state machine with quality gates at every transition:

```mermaid
graph TD
    Start["Owner Request & Selected Task ID(s)<br/>(default: 1 task)"] --> Plan["1. Planning Subagent<br/>(planning-and-task-breakdown)"]
    Plan --> ProposePlan["Propose task files in docs/tasks/<component>/,<br/>links in docs/epics.md, docs/specs/ & docs/adr/"]
    ProposePlan --> ApprPlan{"Owner Approval?"}
    ApprPlan -- "No / Revisions" --> Plan
    ApprPlan -- "Yes (Proceed)" --> Dev["2. Development Subagent<br/>(test-driven-development + refactoring)<br/><i>Spawn fresh context per selected task</i>"]
    Dev --> ImpTask["1st task: branch + separate docs(...) commit;<br/>then TDD commit with task status/History & check.js"]
    ImpTask --> Rev["3. Review Subagent<br/>(code-review)"]
    Rev --> Check{"Any Findings?<br/>(Standards / Spec / Bugs)"}
    Check -- "Yes (Fix with same dev context via send_message)" --> Dev
    Check -- "No (0 Findings)" --> CheckMore{"More Owner-Selected<br/>Tasks Remaining?"}
    CheckMore -- "Yes (Spawn new dev agent with fresh context)" --> Dev
    CheckMore -- "No" --> Handoff["4. Lead Hand-off<br/>(integrity check, check.js, pr-size.js, push, PR)"]
    Handoff --> Done["Complete: PR open"]
```

### The 4 Phases

1. **Planning Phase (`planning` subagent)**
   - Coordinator passes the owner's request and selected task ID(s) (default: one task) directly without inspecting or reading codebase files.
   - Subagent is mandated to load and follow `planning-and-task-breakdown/SKILL.md` and read any nested `AGENTS.md` in every touched component folder (`docs/architecture.md` Section 2.4).
   - Proposes updates to task files under `docs/tasks/<component>/`, one-line task links in `docs/epics.md` (no status checkboxes), `docs/specs/NNNN-<module>.md` (module/feature design), and a new `Proposed` ADR in `docs/adr/` if an architectural decision is needed.
   - Owner approves the proposed edits (and any epic breakdown) before any development starts.
2. **Development Phase (`development` subagent)**
   - Run scope is strictly the owner-selected task ID(s) (default: one task), never all open tasks of an epic. One run = one feature branch from `main` = one PR.
   - Coordinator spawns a **fresh** subagent instance (`invoke_subagent`) per selected task to guarantee clean, isolated context.
   - The first development subagent creates the feature branch from `main` (named after the task, e.g. `feature/t01-4-event-time`; for several tasks, after the first one) and commits approved planning edits (`docs/tasks/`, `docs/epics.md`, `docs/specs/`, `docs/adr/`) alone in a separate `docs(...)` commit before the first TDD commit.
   - Subagent loads `test-driven-development/SKILL.md` and `refactoring/SKILL.md`, commits only tests + code + updating `Status: done` and `History` in the task file under `docs/tasks/<component>/` together (one task = one commit; task ID in every commit message), and verifies with `node scripts/check.js`.
   - Where `refactoring/SKILL.md` calls for tools not configured in this repo (CRAP score, clone check, mutation runner), the subagent states that explicitly and never invents numbers.
3. **Review Phase (`review` subagent)**
   - Coordinator triggers the subagent without inspecting diffs itself.
   - Subagent loads `code-review/SKILL.md` and inspects `git diff` across the five review axes plus conformance to `docs/specs/`, `docs/epics.md`, the task file under `docs/tasks/<component>/`, and any nested `AGENTS.md` for every listed component.
   - Findings are routed directly back to the **same** development subagent instance via `send_message` for remediation within the same working context.
4. **Lead Hand-off (D108)**
   - Once all owner-selected tasks for the run are `Status: done` and approved by review, the loop ends with a hand-off to the lead, who verifies repository integrity, pushes the branch and opens the PR: branch name, commit list, `node scripts/check.js` output, `node scripts/pr-size.js` output (advisory), an English PR description draft, and — when a task completes an epic — the APK path and the epic's manual acceptance scenario for the owner to run on their phone and record in `docs/epics.md` and `docs/journal.md`.
   - The development subagent never pushes or opens a PR; the lead uses `pull-request/SKILL.md` for that step.

---

## Required Dependencies

To execute `agent-loop` in this repository:

| Tool | Purpose |
| :--- | :--- |
| **Git** | Branching, commits, and diff tracking |
| **Node.js** | Running `node scripts/check.js` and `node scripts/pr-size.js` |
| **JDK / Gradle wrapper** | Running `detektAll`, `jvmTest`, `:core:data:assemble`, and `:app-store:assembleDebug` via `scripts/check.js` (the script is the single source of truth for the task list) |
| **Android SDK (platform 36)** | Building the `:core:data` AAR and the `:app-store` debug APK; discovered via `ANDROID_HOME`, `local.properties`, or the platform default |
| **gitleaks** | Secret scanning via `scripts/check.js` |

---

## Usage & Examples

### Invoking via AI Assistant

```text
Use the agent-loop skill to implement task T01.4 from docs/epics.md.
```

### Coordinator Execution Contract

1. **Step 1: Plan Proposal & Owner Approval**
   - Coordinator invokes `planning` subagent with the owner's raw request and selected task ID(s) (default: one task).
   - Subagent proposes edits to `docs/tasks/<component>/`, `docs/epics.md`, `docs/specs/NNNN-<module>.md`, and (if needed) `docs/adr/NNNN-*.md` (`Proposed`).
   - Coordinator presents the proposed edits to the owner for approval.
2. **Step 2: Task-by-Task TDD Implementation**
   - Coordinator iterates only over the owner-selected task ID(s) for the run (one run = one feature branch from `main` = one PR).
   - Spawns a **fresh** `development` subagent via `invoke_subagent` per task and records its `conversationId`.
   - The first development subagent creates the branch (named after the task, or the first task when several are selected) and commits approved planning edits alone in a separate `docs(...)` commit before the first TDD commit.
   - Subagent follows `test-driven-development/SKILL.md` + `refactoring/SKILL.md`, commits only tests + code + updating `Status: done` and `History` in the task file under `docs/tasks/<component>/`, and passes `node scripts/check.js`.
3. **Step 3: Quality Gate Review**
   - Coordinator invokes `review` subagent (`code-review/SKILL.md`) to audit the diff against the 5 axes, `docs/specs/`, `docs/epics.md`, the task file, and nested component `AGENTS.md` files.
   - Findings go back to the **same** `development` subagent via `send_message`.
   - With 0 findings, the loop advances to the next owner-selected task ID in the run (or Step 4 if none remain).
4. **Step 4: Lead Hand-off (D108)**
   - Coordinator delivers branch name, commit list, `node scripts/check.js` output, `node scripts/pr-size.js` output, an English PR description draft, and (when a task completes an epic) the APK path and manual acceptance scenario; the lead pushes and opens the PR.

---

## File Structure & Subagent Skill References

```
agent-loop/
├── README.md               # Overview, dependencies, workflow, and instructions (this file)
└── SKILL.md                # Core execution rules, phase definitions, and constraints
```

### Linked Workspace Skills
- **Planning Subagent**: [planning-and-task-breakdown](../planning-and-task-breakdown/SKILL.md) (Task sizing, vertical slicing, dependency ordering)
- **Development Subagent**: [test-driven-development](../test-driven-development/SKILL.md) and [refactoring](../refactoring/SKILL.md) (Red-Green-Refactor loop, interface seams, cleanup)
- **Review Subagent**: [code-review](../code-review/SKILL.md) (5-axis code quality gate, spec conformance)
- **Optional (owner request only)**: [pull-request](../pull-request/SKILL.md) (Used only when the owner explicitly asks to push/open a PR)
