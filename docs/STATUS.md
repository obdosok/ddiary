# Current Status

- **Branch:** `docs/ep02a-breakdown` (docs PR, branched from `main` at the PR #38 merge commit — e46dff7)
- **Active task:** EP02a planning: breakdown approved by the owner ([D125](journal.md)); new task files T10.22–T10.27, T11.27, T11.28, T04.17–T04.19 and the amended EP02a tasks are in this PR; the Kotlin file-length rule is the separate process PR `process/kotlin-file-length` ([D124](journal.md))
- **Phase:** Owner hand-off
- **Waiting on owner:**
  - merge the `process/kotlin-file-length` PR (changes the check)
  - turn off squash and rebase merges in the GitHub repository settings (merge commits only)
  - optionally allow the lead's `mcp__ccd_pr__set_monitor` in the Claude Code settings
- **Next:** after this PR merges, EP02a PR1 (T11.27 + T10.22, `:app-full` skeleton and empty `:ui-full`) with the developer agent per the [agent-loop runbook](../.claude/skills/agent-loop/SKILL.md); the owner merges PR1 (check change, first EP02 Kotlin PR of the D110 pilot). In parallel the lead writes Docs A (T10.24, T10.25, T10.8) for owner approval. D110 pilot: maximum-depth lead review on every EP02 PR until the checkpoint; after 3 EP02 feature PRs the lead reports the D109 metrics
- **Open PRs:** `process/kotlin-file-length`, `docs/ep02a-breakdown`

## References
- [docs/epics.md](epics.md) — vertical feature epics and delivery order (`EP01`–`EP05`+)
- [docs/architecture.md](architecture.md#24-components-and-module-mapping) — permanent architectural components (`C01`–`C11`) and module mapping
- [docs/tasks/](tasks/) — individual task files and status under `docs/tasks/<component>/`
- [docs/specs/ui/](specs/ui/README.md) — per-screen UI specifications and 8-section template
- [docs/journal.md](journal.md) — project decision log and inbox (D1–D123)
- [docs/research/](research/) — technical and regulatory research notes
- [docs/adr/](adr/) — architectural decision records
