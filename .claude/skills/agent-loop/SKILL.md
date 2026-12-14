---
name: agent-loop
description: Runbook for the lead agent in the ddiary delivery loop (D108, D109) - plan with the owner, run the developer agent headless in a separate clone, review the branch, push, open the PR and merge feature PRs.
metadata:
   version: 2.1.0
---

# Lead Runbook (ddiary)

The lead drives one task, or one epic, to a merged PR: plan with the owner, run the developer agent headless, review the branch, push, open the PR and merge feature PRs. This file is the runbook; the decisions are [D108](../../../docs/journal.md) and [D109](../../../docs/journal.md), and the project rules are [AGENTS.md](../../../AGENTS.md#workflow).

## 1. Roles and when to escalate

The owner holds authority, the lead runs the loop, the developer writes the code. The owner approves epic plans and breakdowns and every architecture change, accepts ADRs, answers escalations, does the phone acceptance and merges process PRs; the lead turns approved plans into developer prompts, runs the developer headless, reviews every branch, pushes, opens PRs and merges feature PRs; the developer commits on the branch it was given and never pushes, opens a PR or merges. When a change is on the escalation list, stop and hand it to the owner instead of merging — the exact lists are in the **Roles** and **Escalate to the owner** bullets of [AGENTS.md](../../../AGENTS.md#workflow) and [D108](../../../docs/journal.md); never work from memory.

## 2. Local setup (machine-specific)

Only this block is machine-specific. Keep the real paths in the lead's local notes, never in the repository; below, `<developer-clone>` and `<metrics-file>` stand for them.

- **Developer CLI:** `%LOCALAPPDATA%\Programs\ai.opencode.desktop\resources\opencode-cli.exe`, the CLI bundled with the OpenCode desktop app. Do not install the npm `opencode-ai` package: it can be older than the desktop database and fail. `opencode-cli` below means this path.
- **Developer clone:** `<developer-clone>`, a separate `git clone` — never a git worktree. Set it up once: `git config core.hooksPath .githooks`, and `git config --local user.name` / `git config --local user.email` to the owner's identity.
- **`gh`:** signed in as the repository owner, with `gh repo set-default obdosok/ddiary`.
- **`JAVA_HOME`:** on Windows, Gradle runs (developer clone and the lead's own) need it pointing at Android Studio's `jbr`.
- **Metrics file:** `<metrics-file>`, outside the repository (D111).

## 3. Resume in a new lead session

Read [docs/STATUS.md](../../../docs/STATUS.md), `gh pr list`, `git -C <clone> status` and `git -C <clone> branch --show-current`, and run the journal inbox grep from [AGENTS.md](../../../AGENTS.md#workflow). Continue from STATUS "Next" — nothing else carries over between sessions (D109). Keep STATUS current (branch, active task, phase, waiting on owner, next) at every phase boundary; it is the resume state.

## 4. Plan

At an epic start, use [planning-and-task-breakdown](../planning-and-task-breakdown/SKILL.md) and get owner approval of the plan, the task files and the Placement table before any development starts ([AGENTS.md](../../../AGENTS.md#workflow)). One task per PR by default.

## 5. Developer run

From the clone, create the branch from `origin/main`, then run the developer in the background:

```bash
cd <developer-clone>
git fetch origin
git switch -c <branch> origin/main
opencode-cli run --standalone --auto --title <task> -m <model> "<prompt>"
```

- Wait for the background notification; never poll (D109).
- `--standalone` starts a private server, which is what loads the project `opencode.json` with the developer guardrails; keep `--auto` so the run does not stop for approvals.
- Never pass `-w`/`--worktree`: the run must stay in the developer clone.
- Model ladder (D108): `opencode/deepseek-v4.1-flash-free` → `deepseek/deepseek-flash` → `deepseek/deepseek-v4-pro` → owner. If the free model stops with a usage-limit error (its daily quota is a few tasks), rerun the same prompt on the next rung; that is not a failed round.
- Review rounds reuse the same session: `opencode-cli session list`, then `opencode-cli run -s <session-id> ...`.
- Model comparison (D111, occasionally): run the same prompt on several models, each in its own checkout of the developer clone (`git -C <clone> worktree add ../ddiary-agent-<model> -b <branch>-<model> origin/main`), review every branch with the same depth, record each in the metrics file, open a PR only for the best branch, then remove the other checkouts and branches.
- The developer's final message is its hand-off. Read only that and the diff, not the run log (D109); when a run exits non-zero or ends without a hand-off, read only the last lines of the log for the error.

## 6. Developer prompt template

```text
Read AGENTS.md and docs/STATUS.md first and follow them.

Task: <task-id> — <task title> (docs/tasks/<component>/<task-id>-<slug>.md).
Owner approval: <plan / breakdown / task reference from the conversation>.

Commits approved; never push, never open a PR.

Setup: you are in your own clone on branch <branch>, created from origin/main <sha>. Do not create or switch branches, do not fetch. Do not use web search.

Run the touched modules' tests during TDD and the full `node scripts/check.js` once before hand-off.

Hand-off (final message): commit list with line counts, `node scripts/check.js` result, `node scripts/pr-size.js` output, and an English PR description.
```

## 7. Integrity check after every run (D108)

```bash
git -C <developer-clone> config --local --list
git -C <developer-clone> log --format='%h %an <%ae> %s' origin/main..<branch>
git -C <developer-clone> branch -vv
```

Confirm: no `core.bare=true` and the expected `user.name`/`user.email`; commit authors on the branch are the owner; only the expected branch changed or appeared; the owner's own checkout config is untouched. The developer report is a claim, not proof — verify before reviewing.

## 8. Review (D109)

Review the diff with [code-review](../code-review/SKILL.md), depth by risk:

| Risk | Depth |
| :--- | :--- |
| docs/process | read the diff |
| ordinary code | full diff + 1–2 mutation probes |
| medical safety, time/zone, storage | full review + edge-case probes |

Do not re-run the full `node scripts/check.js` as a separate step: the pre-push hook on the lead's own push is the proof, and CI runs the full check. The lead is the single reviewer. At most **2 review rounds**, then climb the model ladder.

Quality metric (D109): defects found after merge (phone acceptance, CI, later PRs), targeted at about zero. If the starting model needs escalation or lets defects through on two PRs in a row, move the starting rung up.

## 9. Push and PR

```bash
git -C <developer-clone> push -u origin <branch>
gh pr create --base main --title "<title>" --body-file <body.md>
gh run watch <run-id> --exit-status
```

- The pre-push hook runs the check; a docs-only push skips Gradle and says so (T02.34). CI always runs the full check.
- Wait for CI with `gh run watch` in the background; never poll.
- After each run append a row to the metrics file — developer model, minutes, tokens and cost from `opencode-cli stats --days 0 --models --cost`, review rounds, defects the lead's review caught (D109, D111). Keep these numbers out of the repository and PR bodies; the PR body carries only the change and the lead's review notes.
- Record the outcome in the task file or journal (never set `[decided]`); keep the journal to real decisions only (D109).

## 10. Merge

- **Feature PRs:** the lead runs `gh pr merge <n> --merge` once CI is green and its review is closed.
- **Process PRs and anything on the D108 escalation list:** the owner merges.
- Merge commits only — never squash or rebase.

## 11. Epic close

The owner installs the APK, runs the acceptance scenario and records the result in [docs/epics.md](../../../docs/epics.md) and the journal; only then does the epic become `done`. When the epic's last task merges, hand the owner the APK path and the scenario from `docs/epics.md`.
