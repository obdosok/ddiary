# Current Status

- **Branch:** `chore/metrics-outside-repo` (open process PR #34, branched from `main` at the PR #33 merge commit — 4774ab2)
- **Active task:** `T02.36` compact the journal and enforce the 350-character entry limit
- **Phase:** Owner hand-off
- **Waiting on owner:**
  - merge PR #34 (`chore/metrics-outside-repo`); the lead pushes and opens it
  - EP01 phone acceptance (`T11.8`); EP01 stays in progress until the result is recorded in `docs/epics.md` and the journal
  - turn off squash and rebase merges in the GitHub repository settings (merge commits only)
  - optionally allow the lead's `mcp__ccd_pr__set_monitor` in the Claude Code settings
  - optional: a Telegram channel for owner–lead messages (needs a terminal lead session)
- **Next:** EP02 planning in a fresh lead session (start from the [agent-loop runbook](../.claude/skills/agent-loop/SKILL.md)). D110 pilot: the owner merges the first EP02 Kotlin PR after the lead's maximum-depth review (full diff plus probes, what was checked written in the PR); the lead reviews every EP02 PR at maximum depth until the checkpoint; after 3 EP02 feature PRs the lead reports the D109 metrics (caught and escaped defects, rounds, escalations, cost) for the owner to keep or tighten the D108 merge rule
- **Open PRs:** #34 (`chore/metrics-outside-repo`)

## References
- [docs/epics.md](epics.md) — vertical feature epics and delivery order (`EP01`–`EP05`+)
- [docs/architecture.md](architecture.md#24-components-and-module-mapping) — permanent architectural components (`C01`–`C11`) and module mapping
- [docs/tasks/](tasks/) — individual task files and status under `docs/tasks/<component>/`
- [docs/specs/ui/](specs/ui/README.md) — per-screen UI specifications and 8-section template
- [docs/journal.md](journal.md) — project decision log and inbox (D1–D111)
- [docs/research/](research/) — technical and regulatory research notes
- [docs/adr/](adr/) — architectural decision records
