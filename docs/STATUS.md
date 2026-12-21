# Current Status

- **Branch:** `main`
- **Active task:** EP04 Meal AI stream B; EP02b Manual Meals done and accepted on the owner's phone ([D188](journal.md)); EP03 Real Data & Chart done and accepted on the owner's phone ([D170](journal.md)): companion sync, chart with minimap and jump to date, imported records in History, Level B basics in `full`, Home layout D
  - Widget & Watch Server: plan approved ([D194](journal.md)–[D197](journal.md)), ADR 0009 Proposed; T02.44, T11.30, T11.2, T11.29, T10.40, T11.31 merged; next the overnight phone check (owner installs in the evening; then ADR 0009 acceptance); T11.3 watch server now, off by default (D218), then T11.35
  - Direct CGM (Libre 2): plan approved ([D202](journal.md)); T08.2 and T11.20 in review (owner merges), then the sensor stream; BLE wiring waits for the background service (T11.30) and the NFC shell switch
  - Glucometer Calibration: plan approved ([D212](journal.md)); T08.8 after T08.2, T08.3 after T08.7, then T08.9 and T10.43
- **Program (program lead, [D225](journal.md), [D385](journal.md)–[D390](journal.md)):** four epic leads, each on its own epic branch merged into main after the owner's yes ([D386](journal.md)). Owner priority 2026-12-20 ([D390](journal.md)): Forecast with What-if first, then Activity; EP05 analytics is accepted as a first version to polish later. Prototype v16 is in main. `epic/model` is in main three times ([D309](journal.md), [D310](journal.md), [D317](journal.md), the last with the model parameters screen) and `epic/activity` once ([D360](journal.md), with the Home chart height fix); EP05 is fully merged and its lead has stood down. A `full` debug build with the parameters screen, the forecast overlay and the What-if control went to the owner's phone on 2026-12-20 and is unverified there ([D393](journal.md)):
  - Physiological Model (`epic/model`): research 0009 insulin action timing (4-phase heuristic vs deconvolution) and 0010 ISF, K_carb, IOB/COB first; D290–D319, ADR 0012–0013, module spec 0011, UI spec 0019
  - Forecast, What-if & Alerts (`epic/forecast`): T03.5 and T07.3 now, research 0011 meal absorption, 0012 forecast inertia and predictive hypo after 0009/0010; engine after the model; D320–D349, ADR 0014–0015, module spec 0012, UI spec 0016–0017
  - Activity (`epic/activity`): research 0013 first (owner observation [D388](journal.md)); D350–D364, ADR 0016, UI spec 0018; owns the `:core:data` migrations
  - EP05 analytics (`epic/ep05`): research 0014 metric definitions; D365–D384, ADR 0017, UI spec 0008
  - New task numbers per component (model / forecast / activity / EP05): C01 30–34 / 35–39 / 40–44 / 45–49; C02 60–62 / 63–65 / 66–68 / 69–71; C03 – / 30–34 / 35–39 / 40–44; C04 60–64 / 65–69 / 70–74 / 75–79; C05 – / 20–24 / – / –; C06 – / – / 20–29 / –; C07 – / 20–29 / – / 10–19; C08 20–39 / 40–44 / 45–49 / –; C09 – / 10–29 / – / –; C10 60–64 / 65–74 / 75–79 / 80–89; C11 70–74 / 50–59 / 60–64 / 65–69. The model lead owns the `:data-f` migrations; the program lead keeps D385–D399.
- **Phase:** EP04 implementation
- **Waiting on owner:** the phone acceptance of the forecast build (the 0.5 U What-if step, the Russian wording of the plain value label)
- **Next:** EP04 stream B (T04.33 photos in review, T04.34 label), then the owner's epic priority ([D189](journal.md)): first the Direct CGM (Libre 2) research report, with Widget & Watch Server planning and the NFC pen research in parallel streams; EP05 analytics comes after Additional Level A Sources; EP02b follow-ups in "Later: Meals Follow-ups"; diapilot history import is a Later epic (first look recorded); EP04 history: ([D177](journal.md); stream A done (T05.14 merged), stream B: T10.39, T03.19 and T05.15 merged, T04.32 in review, D181, D187); deferred from EP03: chart marker menu state across rotation, reading header separator cleanup, sync file de-duplication, dots vs line at high zoom; continuous background sync is in Widget & Watch Server (T11.29, [D190](journal.md))
- **NFC Smart Pen (nfcpen lead):** in progress ([D199](journal.md), [D200](journal.md), [D213](journal.md)); done T06.7, T03.20, T06.12, T04.3, T04.2, T06.6, T10.16, T10.41, T04.44, T11.32; next phone acceptance with the owner's pen
- **Open PRs:** none; each epic lead opens its own feature PRs into its epic branch

## References
- [docs/epics.md](epics.md) — vertical feature epics and delivery order (`EP01`–`EP05`+)
- [docs/architecture.md](architecture.md#24-components-and-module-mapping) — permanent architectural components (`C01`–`C11`) and module mapping
- [docs/tasks/](tasks/) — individual task files and status under `docs/tasks/<component>/`
- [docs/specs/ui/](specs/ui/README.md) — per-screen UI specifications and 8-section template
- [docs/journal.md](journal.md) — project decision log and inbox (D1–D123)
- [docs/research/](research/) — technical and regulatory research notes
- [docs/adr/](adr/) — architectural decision records
