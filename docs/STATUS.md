# Current Status

- **Branch:** `main`
- **Active task:** EP04 Meal AI stream B; EP02b Manual Meals done and accepted on the owner's phone ([D188](journal.md)); EP03 Real Data & Chart done and accepted on the owner's phone ([D170](journal.md)): companion sync, chart with minimap and jump to date, imported records in History, Level B basics in `full`, Home layout D
  - Widget & Watch Server: plan approved ([D194](journal.md)–[D197](journal.md)), ADR 0009 Proposed; next T02.44 (manifest rules, owner merges), T11.30 and T11.2 in parallel, then T11.29 with the overnight phone check, T10.40, T11.31 (R3); T11.3 after Direct CGM
  - Direct CGM (Libre 2): plan approved ([D202](journal.md)); T08.2 and T11.20 in review (owner merges), then the sensor stream; BLE wiring waits for the background service (T11.30) and the NFC shell switch
  - Glucometer Calibration: research 0008 and plan proposed ([D207](journal.md), [D208](journal.md)); tasks after Direct CGM's T08.2 and T08.7
- **Phase:** EP04 implementation
- **Waiting on owner:** none
- **Next:** EP04 stream B (T04.33 photos in review, T04.34 label), then the owner's epic priority ([D189](journal.md)): first the Direct CGM (Libre 2) research report, with Widget & Watch Server planning and the NFC pen research in parallel streams; EP05 analytics comes after Additional Level A Sources; EP02b follow-ups in "Later: Meals Follow-ups"; diapilot history import is a Later epic (first look recorded); EP04 history: ([D177](journal.md); stream A done (T05.14 merged), stream B: T10.39, T03.19 and T05.15 merged, T04.32 in review, D181, D187); deferred from EP03: chart marker menu state across rotation, reading header separator cleanup, sync file de-duplication, dots vs line at high zoom; continuous background sync is in Widget & Watch Server (T11.29, [D190](journal.md))
- **NFC Smart Pen (nfcpen lead):** planned and approved ([D199](journal.md), [D200](journal.md)); next T03.20 and T06.12 in parallel, then T04.3 + T04.2, T06.6, T10.16, T10.41, T11.32
- **Open PRs:** epic priority docs PR (D189, D190)

## References
- [docs/epics.md](epics.md) — vertical feature epics and delivery order (`EP01`–`EP05`+)
- [docs/architecture.md](architecture.md#24-components-and-module-mapping) — permanent architectural components (`C01`–`C11`) and module mapping
- [docs/tasks/](tasks/) — individual task files and status under `docs/tasks/<component>/`
- [docs/specs/ui/](specs/ui/README.md) — per-screen UI specifications and 8-section template
- [docs/journal.md](journal.md) — project decision log and inbox (D1–D123)
- [docs/research/](research/) — technical and regulatory research notes
- [docs/adr/](adr/) — architectural decision records
