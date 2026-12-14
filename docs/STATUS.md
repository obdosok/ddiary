# Current Status

- **Branch:** `docs/ui-design-phase` (docs and process PR, branched from `main` at the PR #36 merge commit — b08571e)
- **Active task:** UI design phase: navigation map, design system, and clickable prototype v5 approved (D114); meal fields from the prototype review in spec 3.2 (D115); prototype v6 with the UX review fixes approved (D117); v6 consistency audit answered and prototype v7 awaiting approval (D118, D119)
- **Phase:** Owner hand-off
- **Waiting on owner:**
  - approve prototype v7, then merge the `docs/ui-design-phase` PR (it changes the Definition of Ready, so the owner merges it)
  - turn off squash and rebase merges in the GitHub repository settings (merge commits only)
  - optionally allow the lead's `mcp__ccd_pr__set_monitor` in the Claude Code settings
  - optional: a Telegram channel for owner–lead messages (needs a terminal lead session)
- **Next:** a docs PR that aligns spec, architecture, module specs, epics, and tasks with the prototype (v6 consistency audit, D118, D119); then EP02 planning in a fresh lead session (start from the [agent-loop runbook](../.claude/skills/agent-loop/SKILL.md)), with the approved [UI prototype v6](specs/ui/prototype/README.md) as input for the EP02 screens (meal duration, component texture, and dish mark from D115 reach the meal domain types). D110 pilot: the owner merges the first EP02 Kotlin PR after the lead's maximum-depth review (full diff plus probes, what was checked written in the PR); the lead reviews every EP02 PR at maximum depth until the checkpoint; after 3 EP02 feature PRs the lead reports the D109 metrics (caught and escaped defects, rounds, escalations, cost) for the owner to keep or tighten the D108 merge rule
- **Open PRs:** `docs/ui-design-phase`

## References
- [docs/epics.md](epics.md) — vertical feature epics and delivery order (`EP01`–`EP05`+)
- [docs/architecture.md](architecture.md#24-components-and-module-mapping) — permanent architectural components (`C01`–`C11`) and module mapping
- [docs/tasks/](tasks/) — individual task files and status under `docs/tasks/<component>/`
- [docs/specs/ui/](specs/ui/README.md) — per-screen UI specifications and 8-section template
- [docs/journal.md](journal.md) — project decision log and inbox (D1–D119)
- [docs/research/](research/) — technical and regulatory research notes
- [docs/adr/](adr/) — architectural decision records
