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

From the clone, create the branch from `origin/main`, write the prompt (section 6) to a file outside the repository, then run [`scripts/agent-run.js`](../../../scripts/agent-run.js) from the lead's checkout in the background:

```bash
git -C <developer-clone> fetch origin
git -C <developer-clone> switch -c <branch> origin/main
node scripts/agent-run.js --clone <developer-clone> --cli <opencode-cli> --prompt-file <prompt-file> \
  --title <task> --user-name <owner-name> --user-email <owner-email> --metrics-file <metrics-file>
```

The script (T02.39) runs `opencode-cli run --standalone --auto` in the clone and does what the lead used to do by hand:

- **Watchdog** (owner, 2026-12-14, replaces D109's "never poll" for developer runs): progress is a working-tree or `HEAD` change in the clone or a new CLI event; none within 6 minutes of start, or for 10 minutes later, kills only the run's own process tree and reruns once as a fresh session. A second stall exits `2`.
- **Model ladder** (D108): starts at `--model` (default the first rung); a "Free usage limit reached" error reruns the same prompt on the next rung of `--ladder` (default `opencode/deepseek-v4.1-flash-free,deepseek/deepseek-flash,deepseek/deepseek-v4-pro`); that is not a failed round. Exhausted ladder exits `3` — escalate to the owner.
- **Integrity check** (section 7), then the hand-off and session id on stdout, and one row in `<metrics-file>` (model, minutes, tokens and cost from the run's own events); the script refuses a metrics path inside the repository or the clone (D111).
- **Exit codes:** `0` hand-off ready, `2` stalled twice, `3` ladder exhausted, `4` integrity failed, `5` run failed or no hand-off, `6` overall timeout (`--timeout-min`, default 90), `1` bad arguments. On a non-zero exit the last output lines are printed; read only those, never the whole log (D109).

Notes:

- `--standalone` starts a private server, which is what loads the project `opencode.json` with the developer guardrails; `--auto` keeps the run from stopping for approvals. Never pass `-w`/`--worktree`.
- Review rounds reuse the session: pass `--session <id>` from the previous hand-off.
- Model comparison (D111, occasionally): run the same prompt on several models, each in its own checkout of the developer clone (`git -C <clone> worktree add ../ddiary-agent-<model> -b <branch>-<model> origin/main`, then `--clone` that checkout), review every branch with the same depth, open a PR only for the best branch, then remove the other checkouts and branches.
- The hand-off is a claim, not proof: read it and the diff, then run the pre-review (section 8).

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

`agent-run.js` checks after every run and exits `4` on any problem: `core.bare` is not `true`; the clone's local `user.name`/`user.email` are the owner's; every commit in `<base>..HEAD` is by the owner; the branch is the one the run started on; no remote-tracking ref changed (nothing pushed or fetched). On exit `4`, stop and repair the clone before anything else; also confirm the owner's own checkout config is untouched.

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
- `agent-run.js` appends the metrics row; after the review fill in its rounds and the defects the lead's review caught (D109, D111). Keep these numbers out of the repository and PR bodies; the PR body carries only the change and the lead's review notes.
- Record the outcome in the task file or journal (never set `[decided]`); keep the journal to real decisions only (D109).

## 10. Merge

- **Feature PRs:** the lead runs `gh pr merge <n> --merge` once CI is green and its review is closed.
- **Process PRs and anything on the D108 escalation list:** the owner merges.
- Merge commits only — never squash or rebase.

## 11. Epic close

The owner installs the APK, runs the acceptance scenario and records the result in [docs/epics.md](../../../docs/epics.md) and the journal; only then does the epic become `done`. When the epic's last task merges, hand the owner the APK path and the scenario from `docs/epics.md`.
