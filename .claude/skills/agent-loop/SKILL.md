---
name: agent-loop
description: Runbook for the lead agent in the ddiary delivery loop (D108, D109) - plan with the owner, run the developer agent headless in a separate clone with scripts/agent-run.js, pre-review and review the branch, push, open the PR, merge feature PRs, and the scheduled lead loop.
metadata:
   version: 3.7.1
---

# Lead Runbook (ddiary)

The lead drives one task, or one epic, to a merged PR: plan with the owner, run the developer agent headless, review the branch, push, open the PR and merge feature PRs. This file is the runbook; the decisions are [D108](../../../docs/journal.md) and [D109](../../../docs/journal.md), and the project rules are [AGENTS.md](../../../AGENTS.md#workflow).

## 1. Roles and when to escalate

The owner holds authority, the lead runs the loop, the developer writes the code. The owner approves epic plans and breakdowns and every architecture change, accepts ADRs, answers escalations, does the phone acceptance and merges process PRs; the lead turns approved plans into developer prompts, runs the developer headless, reviews every branch, pushes, opens PRs and merges feature PRs; the developer commits on the branch it was given and never pushes, opens a PR or merges. When a change is on the escalation list, stop and hand it to the owner instead of merging — the exact lists are in the **Roles** and **Escalate to the owner** bullets of [AGENTS.md](../../../AGENTS.md#workflow) and [D108](../../../docs/journal.md); never work from memory.

**Decisions while an epic runs (owner, 2026-12-15, [D131](../../../docs/journal.md)).** The lead runs the whole epic this way:

- **Stop and ask** only for a decision that is expensive to undo (architecture, a dependency from a new group or any plugin — D132, medical safety, a spec contradiction) **and** blocks the next planned work.
- **Otherwise decide and keep going:** a default, a wording, a reading of an unclear spec line, or a draft spec the owner still has to approve does not stop the loop; a decision that can wait is deferred and the next task in the plan is taken. Never idle on a confirmation request.
- **Every report to the owner** lists the decisions taken (for confirmation after the fact), the deferred decisions, and any blocker, each as its own short list.
- **Between epics** the owner steps in: the epic close (section 12) and the next epic's plan and breakdown stay owner gates.

**Epic lead and stream leads (owner, 2026-12-15, [D134](../../../docs/journal.md)).** An epic with independent parts runs as parallel streams:

- **Epic lead** (one session per epic): plans the epic and gets the owner's approval (section 4), splits the approved tasks into 2–3 streams where they do not depend on each other, starts one stream-lead session per stream with a short brief (its tasks in order, its branch names, which shared files it owns), and coordinates across streams. It is the only one who talks to the owner, and it reports per D131 (decided, deferred, blockers), collecting the stream leads' reports.
- **Stream lead** (one session per stream): runs this runbook from section 5 for its own tasks — developer runs with `agent-run.js`, `pre-review.js`, its own review (spec check, mutation probes, section 9), push, PR, and merging feature PRs on green CI — and reports each merge, decision and blocker to the epic lead, not to the owner. Escalation items (section 1) go to the epic lead, who takes them to the owner.
- **Clones per stream:** each stream lead has two developer clones of its own (section 2), never another stream's. While the lead reviews PR N from one clone, the developer builds the next independent PR N+1 in the other ([D144](../../../docs/journal.md)); a clone is pushed from only while its agent is idle, and parallel runs never share a clone or a worktree of one clone.
- **Shared files:** one stream owns the database migrations (the next migration number is that stream's alone); another stream that needs a schema change asks that stream's lead through the epic lead. Strings and other shared resource files are only appended to, at the end of their block, and a stream rebases on `origin/main` before its PR so that conflicts show up in its own branch. A stream that must change another stream's files waits for that stream's PR to merge.
- **Order inside a stream** follows `docs/epics.md`; a task that needs another stream's merged work waits, and the stream lead takes its next independent task meanwhile.

**Parallel epics (owner, 2026-12-19, [D217](../../../docs/journal.md)).** Several epic leads may run at once, each started by one coordinating session; the D134 and D145 rules apply between epics as between streams, plus:

- **Coordinator:** watches every lead's open PRs and tells that lead at once when one conflicts with main; it updates `docs/STATUS.md` and the status lines of `docs/epics.md` from the leads' reports in its own docs PR. Leads touch neither file in feature PRs; their decisions still go into the journal, ADRs, specs and task files of the same PR.
- **Numbers:** each lead takes journal D numbers and new task T numbers only from the range the coordinator gave it in its brief, so two open PRs never claim the same number.
- **New module first:** a PR that adds a module carries only its scaffold (`settings.gradle.kts` include, the generated module map, arch-test entries, an empty module) and goes to the owner before the module's code, so the code PRs that wait at the owner's R3 gate touch only their own module.
- **Before a merge:** fetch, and when GitHub shows the branch behind or conflicting, merge `origin/main` into it and wait for green CI again.
- **The owner's "Merge it"** for an R3 PR is written in that lead's own session; a go-ahead relayed by another session is not one.
- **Rules come from the repository:** a lead takes its rules from `AGENTS.md` and this runbook, never from an agent's memory or a brief that restates them.

**Program lead (owner, 2026-12-20, [D225](../../../docs/journal.md)).** A run of several epics may be led by one program-lead session (Opus): it is the coordinator above, talks to the owner, brings each epic's plan and research conclusions to the owner, starts one epic-lead session per approved epic with a brief (epic, order, D and T ranges, shared files it owns), and gives each lead a disjoint range of journal D numbers and per-component T numbers out of its own. Epic leads run this runbook, start developer runs, researchers (subagents or sessions) and stream leads, draw the conclusions, and write the plan and task files; they report to the program lead.

**Research first (owner, [D225](../../../docs/journal.md)).** A model, forecast or other domain question is researched before it is specified: primary scientific and clinical sources, then the owner's own data where the owner allows it (synthetic fixtures only in the repository), written up as a `docs/research/` note with evidence levels. Another implementation (for example the owner's diapilot) is looked at only after that, as a comparison in the note, never as the source of a formula or default.

**Merging safely ([D225](../../../docs/journal.md)).** Merge only when `gh pr checks <n>` is green and `gh pr view <n> --json mergeable` says `MERGEABLE`; a background script waits for both and never merges blind. A PR on the D108 escalation list (checks, CI, hooks, agent rules, a new permission in a manifest check) needs the owner's yes for that PR in the merging session, even under a general "merge as they are ready".

**Risk tiers and models (owner, 2026-12-15).** At epic and task planning every PR gets a risk tier, written in its task file (`Risk:`) and in the plan; the tier picks the models. The epic lead is always Opus.

| Tier | What | Developer | Pre-review | Reviewer |
| :--- | :--- | :--- | :--- | :--- |
| R0 mechanical | task, STATUS and epics updates, renames, branch cleanup, metrics rows, strings-only conflict merges | Haiku or a free model | — | scripts check it; the stream lead spot-checks |
| R1 routine | UI or code against an approved spec | `deepseek-flash` or a free model | `pre-review.js` | stream lead on Sonnet |
| R2 data integrity | migrations, write paths, dedup, revisions, deletions, sync cursor, source pinning | `deepseek-flash` (`deepseek-v4-pro` on the ladder) | `pre-review.js` | stream lead on Opus; mutation probes mandatory |
| R3 safety or architecture | Level B/F, anything that could read as advice, architecture changes | as R2 | `pre-review.js` | Opus lead, then the owner's gate |

- A stream's lead model follows its highest tier (start the session with `model: "sonnet"` for an R1-only stream).
- **Trial rule:** the epic lead re-reviews the first PR of every Sonnet-led stream itself; if the stream lead missed what Opus would have caught, that stream switches to Opus.
- Every PR's models, cost and defects caught (by pre-review, the lead, or after merge) go into `<metrics-file>`, so the tiers are tuned from data, for example whether a free model is good enough for R0/R1 development.

## 2. Local setup (machine-specific)

Only this block is machine-specific. Keep the real paths in the lead's local notes, never in the repository; below, `<developer-clone>` and `<metrics-file>` stand for them.

- **Developer CLI:** `%LOCALAPPDATA%\Programs\ai.opencode.desktop\resources\opencode-cli.exe`, the CLI bundled with the OpenCode desktop app. Do not install the npm `opencode-ai` package: it can be older than the desktop database and fail. `opencode-cli` below means this path.
- **Developer clone:** `<developer-clone>`, a separate `git clone` — never a git worktree. Set it up once: `git config core.hooksPath .githooks`, and `git config --local user.name` / `git config --local user.email` to the owner's identity.
- **`gh`:** signed in as the repository owner, with `gh repo set-default obdosok/ddiary`.
- **`JAVA_HOME`:** on Windows, Gradle runs (developer clone and the lead's own) need it pointing at Android Studio's `jbr`.
- **Metrics file:** `<metrics-file>`, outside the repository (D111).
- **SSH keepalive:** the pre-push check can outlast GitHub's SSH idle timeout and the push then sends nothing; in every clone that pushes, set `git config core.sshCommand "ssh -o ServerAliveInterval=30 -o ServerAliveCountMax=40"` ([D225](../../../docs/journal.md)).
- **Build slots** ([D216](../../../docs/journal.md)): every Gradle build of this user — the pre-push and full `check.js` Gradle step and the developer's `node scripts/build-slot.js gradle ...` — takes one of `DDIARY_BUILD_SLOTS` (default 2) machine-wide slots and otherwise waits, so parallel leads and developer runs queue instead of exhausting memory; the lead's own Gradle runs go through the same wrapper. CI skips the slot.

## 3. Resume in a new lead session

Read [docs/STATUS.md](../../../docs/STATUS.md), `gh pr list`, `git -C <clone> status` and `git -C <clone> branch --show-current`, and run the journal inbox grep from [AGENTS.md](../../../AGENTS.md#workflow). Continue from STATUS "Next" — nothing else carries over between sessions (D109). Keep STATUS current (branch, active task, phase, waiting on owner, next) at every phase boundary; it is the resume state.

## 4. Plan

At an epic start, use [planning-and-task-breakdown](../planning-and-task-breakdown/SKILL.md) and get owner approval of the plan, the task files and the Placement table before any development starts ([AGENTS.md](../../../AGENTS.md#workflow)). One task per PR by default.

Parallel developers are not capped; plan to keep merge conflicts low ([D145](../../../docs/journal.md)):
- Give each stream, and each of a stream's two clones, disjoint files; the plan names who owns which shared file. A second clone's PR never touches the files of the first clone's open PR.
- One stream owns all the epic's database migrations.
- App shell wiring goes into per-feature files (a destination, its helpers and its wiring in the feature's own file), so streams never edit the same function in `AppShell.kt`.
- String keys go in per-feature blocks in `strings.xml` (en and ru), not all at the file's end; spec text likewise goes in per-feature bullets, not into a paragraph another stream is extending.
- A PR that adds a port method updates every implementation and fake on main, in every module's test sources, in the same PR; other branches merge origin/main before the final check and fix their own new fakes.
- Never stack a PR on another PR's branch: merged branches are not deleted here, so GitHub does not retarget it and the merge lands in a dead branch. Open the PR once its base is in main, against main.
- Merge each PR promptly after green CI; the next branch starts from fresh origin/main.

The epic lead also owns the epic's security and performance ([D156](../../../docs/journal.md)): at planning, update `docs/security/threat-model.md` for any new trust boundary and design the range reads and indexes the screens need; at the retro, run a security and performance pass (trust boundaries, manifest, growing-table queries, timers, battery) and bring the findings to the owner, who decides. Optionally, once the first user-visible UI PR merges, install that build on the owner's phone with [phone-acceptance](../phone-acceptance/SKILL.md) for a short look.

Every task gets an expected size at planning (S up to 150, M up to 500, L up to 1000 lines of main code and docs, tests excluded, D133).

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
- **Runner** ([D163](../../../docs/journal.md)): `--runner claude` drives the Claude Code CLI instead of OpenCode (`--cli` the real `claude.exe`, not the `.cmd` shim; prompt on stdin; `acceptEdits` with the tools Bash, Read, Edit, Write, Glob, Grep and the `opencode.json` denies as `permissions.deny` (push, `gh`, `curl`, branch and config changes, `--no-verify`, secret files, hooks, CI and detekt config; leading wildcards catch an `rtk`-rewritten command, [D166](../../../docs/journal.md)); no attribution lines; default ladder `claude-haiku-5-5,claude-sonnet-5-5`). Use Sonnet for L and M tasks and Haiku for S tasks and small fix rounds; check every test or guard change in the diff (the Haiku trial weakened a guard).
- **Integrity check** (section 7), then the hand-off and session id on stdout, and one row in `<metrics-file>` (model, minutes, tokens and cost from the run's own events); the script refuses a metrics path inside the repository or the clone (D111).
- **Exit codes:** `0` hand-off ready, `2` stalled twice, `3` ladder exhausted, `4` integrity failed, `5` run failed or no hand-off, `6` overall timeout (`--timeout-min`, default 90), `1` bad arguments. On a non-zero exit the last output lines are printed; read only those, never the whole log (D109).

Notes:

- `--standalone` starts a private server, which is what loads the project `opencode.json` with the developer guardrails; `--auto` keeps the run from stopping for approvals. Never pass `-w`/`--worktree`.
- Review rounds start a **fresh session** (no `--session`): the prompt lists each finding with its `file:line`, the files to touch, and the tests to add. A run's context only grows (one EP03 run went from 13k to 281k tokens over 92 steps, about 16.5M input tokens in all), so continuing a session makes every step of the next round pay for the whole first round ([D149](../../../docs/journal.md)).
- Give a run a timeout that fits its size (`--timeout-min 40` for a ~500-line PR): a stuck run burns tokens on every step.
- Model comparison (D111, occasionally): run the same prompt on several models, each in its own separate clone (never a worktree of the developer clone, section 2; `--clone` that clone), review every branch with the same depth, open a PR only for the best branch, then remove the other checkouts and branches.
- The hand-off is a claim, not proof: read it and the diff, then run the pre-review (section 8).

## 6. Developer prompt template

```text
Read AGENTS.md and docs/STATUS.md first and follow them.

Task: <task-id> — <task title> (docs/tasks/<component>/<task-id>-<slug>.md).
Owner approval: <plan / breakdown / task reference from the conversation>.

Commits approved; never push, never open a PR.

Setup: you are in your own clone on branch <branch>, created from origin/main <sha>. Do not create or switch branches, do not fetch. Do not use web search.

A task's "`node scripts/check.js` passes" is proved by the pre-push hook and CI, not by you. Run only the touched modules' tests: during TDD and once more before hand-off and their `detektAll` (plain `detekt` skips test source sets), plus `:arch-test:jvmTest` (for example `node scripts/build-slot.js gradle -q :diary:jvmTest :diary:detektAll :core:data:jvmTest :core:data:detektAll :arch-test:jvmTest`), plus `node scripts/check.js --fast` for docs. Do not run the full `node scripts/check.js`: the pre-push full check is the gate. Run Gradle only through `node scripts/build-slot.js gradle ...`, never `./gradlew` directly: it waits for a free machine-wide build slot (D216). Run it quietly (`-q`) so only failures are printed, and rerun only the failing test class while fixing it.

Reading (every tool output stays in your context and is re-sent on every later step):
- Read only what you need: find the heading or symbol with grep, then read that range; never read a whole spec or a large test file to find one section.
- Do not re-read a file you have already read unless you changed it.
- Start from the files and sections listed under "Context" below.

Context: <the lead lists the exact files, spec sections and line ranges this task needs, the key rules that apply, and the fakes to update>

First-round checklist (each item has come back in review before; check every one that applies before hand-off):
- A test for every failure branch: storage failure logged once, unexpected failure logged once, cancellation rethrown.
- In-flight state in the UiState: no double submit, no dismiss mid-write, and a late completion applies only to its own record.
- Both record types (glucose and insulin, and meals when present) covered end to end.
- Unicode-safe text matching: no SQLite `LOWER` for non-ASCII text.
- New port methods are abstract and every fake implements them; fakes apply the same filters as the adapter (soft-deleted rows hidden).
- Never write a display-rounded value back to storage.
- Spec strings and specs updated in the same change as the code.
- No check worked around: no always-true or always-false condition, `@Suppress` or reshuffled code to quiet detekt, and no formatting squeezed to stay under a length limit; split by responsibility or report the limit in the hand-off.

Hand-off (final message): commit list with line counts, the touched modules' test results, the checklist items that applied, `node scripts/pr-size.js` output, and an English PR description.
```

## 7. Integrity check after every run (D108)

`agent-run.js` checks after every run and exits `4` on any problem: `core.bare` is not `true`; the clone's local `user.name`/`user.email` are the owner's; every commit in `<base>..HEAD` is by the owner; the branch is the one the run started on; the run branch's remote-tracking ref did not change (nothing of the run was pushed or fetched; a lead's push of another branch from the same clone is not a problem). On exit `4`, stop and repair the clone before anything else; also confirm the owner's own checkout config is untouched.

## 8. Pre-review (D113)

Before the lead review, run a cheap fresh-context adversarial pre-review of the branch (T02.41):

```bash
node scripts/pre-review.js --repo <developer-clone> --cli <opencode-cli> --base origin/main --head <branch> \
  --task docs/tasks/<component>/<task-file>.md --out <findings-file>
```

- It clones `--repo` into a throwaway temp directory detached at `--head`, runs `deepseek/deepseek-flash` (`--model`) with OpenCode's read-only `plan` agent and the checklist in [pre-review-prompt.md](pre-review-prompt.md), and writes the final message to `<findings-file>`, outside the repository. It never edits, pushes or approves; exit `0` means findings were written.
- Read the findings before the diff. Each one is a lead to verify, not a verdict: a confirmed finding goes into the review round like the lead's own; a false one is dropped silently. Count confirmed findings in the metrics row as "caught by pre-review".

## 9. Review (D109)

Review the diff with [code-review](../code-review/SKILL.md), depth by risk:

| Risk | Depth |
| :--- | :--- |
| docs/process | read the diff |
| ordinary code | full diff + 1–2 mutation probes |
| medical safety, time/zone, storage | full review + edge-case probes |

Nobody runs the full `node scripts/check.js` as a separate step: the pre-push hook on the lead's own push checks the touched modules and their dependents, and CI runs the full check ([D144](../../../docs/journal.md), [D165](../../../docs/journal.md)). Set `DDIARY_PRE_PUSH_FULL=1` on a push to force the full check locally. The lead is the single reviewer. At most **2 review rounds**, then climb the model ladder.

Size check ([D156](../../../docs/journal.md)): compare the branch's `node scripts/pr-size.js` main lines with the task's expected size. At twice the estimate or more, ask whether the change could be half as large; the lead writes one line of reason in the PR body or sends the branch back for a simpler change. It is a signal, never a reason to compress formatting or drop tests.

Quality metric (D109): defects found after merge (phone acceptance, CI, later PRs), targeted at about zero. If the starting model needs escalation or lets defects through on two PRs in a row, move the starting rung up.

## 10. Push and PR

```bash
git -C <developer-clone> push -u origin <branch>
gh pr create --base main --title "<title>" --body-file <body.md>
gh run watch <run-id> --exit-status
```

- **Before every push and before opening the PR** ([D222](../../../docs/journal.md)): `git fetch origin` and `git merge origin/main` into the branch, resolve, and rerun the touched modules' tests, so the pushed branch and the PR start on current main (the journal merges by itself, D221).
- Push from a developer clone only while its agent is idle (no `agent-run.js` running in it); a push or fetch during a run of the same branch fails the integrity check.
- The pre-push hook runs the check; a docs-only push skips Gradle and says so (T02.34). CI always runs the full check.
- Wait for CI with `gh run watch` in the background; never poll.
- The PR body has a **Decisions** section: each decision not fixed by the spec or task, who made it (developer, stream lead, epic lead, owner), and every deviation from a spec or a module `AGENTS.md` rule; `none` when there is none ([D156](../../../docs/journal.md)).
- `agent-run.js` appends the metrics row; after the review fill in its rounds and the defects the lead's review caught (D109, D111). Keep these numbers out of the repository and PR bodies; the PR body carries only the change and the lead's review notes.
- Record the outcome in the task file or journal (never set `[decided]`); keep the journal to real decisions only (D109).

## 11. Merge

- **Feature PRs:** the lead runs `gh pr merge <n> --merge` once CI is green and its review is closed.
- **Process PRs and anything on the D108 escalation list:** the owner merges.
- Merge commits only — never squash or rebase.
- No attribution anywhere: no "Generated with" line in a PR body and no `Co-Authored-By` trailer in a commit ([D217](../../../docs/journal.md)); commit messages stay short.

## 12. Epic close

The owner installs the APK, runs the acceptance scenario and records the result in [docs/epics.md](../../../docs/epics.md) and the journal; only then does the epic become `done`. When the epic's last task merges, hand the owner the APK path and the scenario from `docs/epics.md`.

## 13. Scheduled lead loop (T02.42)

A scheduled lead run drives the next ready task to a merged feature PR without an open lead session. It is a local scheduled task of the Claude desktop app (it needs the developer clone, `opencode-cli` and `gh` on this machine), so it runs only while the app is open and the computer is awake. The owner creates it after this runbook is merged; agents never create, enable or widen it.

Each run, in order, and one task per run:

1. **Resume or pick.** Do section 3. If a loop PR is open, continue it (CI, review round, merge) instead of starting a new task. Otherwise take the first task in STATUS "Next" whose task file is `ready` and whose plan or breakdown the owner approved (a journal entry or the task's History says so). No such task: notify "backlog empty" and stop.
2. **Develop.** Write the prompt (section 6) and run `agent-run.js` (section 5). Exit `0`: go on. Exit `2` (stalled twice), `3` (ladder exhausted), `4` (integrity failed), `5` or `6`: stop and notify.
3. **Review.** Run `pre-review.js` (section 8), then review (section 9). At most 2 review rounds through `agent-run.js --session`; after that the ladder rule applies.
4. **Push and merge.** Push and open the PR (section 10); wait for CI with `gh run watch` in the background; merge a feature PR with `gh pr merge <n> --merge` only after green CI and a closed review (section 11). Update STATUS and the task file, then stop: the next run takes the next task.

**Stop and notify** (a push notification with the PR or task and the reason, then end the run without merging) on every escalation item: an architecture change (new module, boundary or ADR); a dependency from a group not yet in the build or any plugin (D132); anything touching medical safety (Level B/F, out-of-range handling, wording that could read as advice); a spec contradiction; the model ladder exhausted; a branch over the 1000-line hard limit; any change to process files (`AGENTS.md`, `.claude/`, `opencode.json`, `.githooks/`, `.github/`, `scripts/check.js`, `config/detekt/`); a task that needs a phone acceptance or closes an epic (section 12); and any failure the run cannot explain. Also notify when a feature PR is merged.

**Pause.** The owner turns the task off in the desktop app's scheduled tasks list (or asks any session to set it to disabled); a run in progress finishes its current step and stops. Nothing in the repository enables it.

**Schedule** (the owner creates it; local time): task id `ddiary-lead-loop`, cron `0 9-21/3 * * *` (every 3 hours from 09:00 to 21:00), folder: the lead's ddiary checkout, prompt:

```text
You are the ddiary lead in a scheduled run. Read AGENTS.md and .claude/skills/agent-loop/SKILL.md and follow section 13 exactly: one task per run, D108 escalation list, never merge a process PR or anything on the escalation list. Real paths are in the lead's local notes. Notify the owner with a push notification on every stop and every merge. Never create, change or enable scheduled tasks.
```
