# Current Status

- **Branch:** `docs/prototype-alignment` (docs PR, branched from `main` at the PR #37 merge commit — 864f81a)
- **Active task:** UI design phase: navigation map, design system, and clickable prototype v5 approved (D114); meal fields from the prototype review in spec 3.2 (D115); prototype v6 with the UX review fixes approved (D117); v6 consistency audit answered and prototype v7 approved (D118, D119); docs aligned with prototype v7, EP02 split into EP02a and EP02b (D120)
- **Phase:** Owner hand-off
- **Waiting on owner:**
  - merge the `docs/prototype-alignment` PR (spec and architecture changes)
  - decide the `full` UI slots (ADR 0004) and any navigation, icon, or image-loader dependency ([0006-ui-core](specs/0006-ui-core.md))
  - turn off squash and rebase merges in the GitHub repository settings (merge commits only)
  - optionally allow the lead's `mcp__ccd_pr__set_monitor` in the Claude Code settings
  - optional: a Telegram channel for owner–lead messages (needs a terminal lead session)
- **Next:** EP02a planning in a fresh lead session (start from the [agent-loop runbook](../.claude/skills/agent-loop/SKILL.md)), with the approved [UI prototype v7](specs/ui/prototype/README.md) and the [EP02a planning notes](epics.md#ep02a--app-shell--diary) as input (new tasks and the amendments listed there). D110 pilot: the owner merges the first EP02 Kotlin PR after the lead's maximum-depth review (full diff plus probes, what was checked written in the PR); the lead reviews every EP02 PR at maximum depth until the checkpoint; after 3 EP02 feature PRs the lead reports the D109 metrics (caught and escaped defects, rounds, escalations, cost) for the owner to keep or tighten the D108 merge rule
- **Open PRs:** `docs/prototype-alignment`

## References
- [docs/epics.md](epics.md) — vertical feature epics and delivery order (`EP01`–`EP05`+)
- [docs/architecture.md](architecture.md#24-components-and-module-mapping) — permanent architectural components (`C01`–`C11`) and module mapping
- [docs/tasks/](tasks/) — individual task files and status under `docs/tasks/<component>/`
- [docs/specs/ui/](specs/ui/README.md) — per-screen UI specifications and 8-section template
- [docs/journal.md](journal.md) — project decision log and inbox (D1–D120)
- [docs/research/](research/) — technical and regulatory research notes
- [docs/adr/](adr/) — architectural decision records
