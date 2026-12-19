# 0006 — FreeStyle Libre 2 Direct Reading: Feasibility, IP, and Coexistence

## Question

Can ddiary's `full` edition read a FreeStyle Libre 2 / 2 Plus sensor directly (NFC activation and readout, BLE streaming) without the local companion, and under which legal, licensing, and practical constraints? This is the go / no-go first look the owner asked for before any ADR, spec, or code ([D190](../journal.md)); it covers the research tasks [T11.13](../tasks/C11/T11.13-research-libre2-nfc-activation-and-readout.md)–[T11.18](../tasks/C11/T11.18-research-libre2-regional-variants.md) at feasibility depth. Byte-level protocol notes come only after a go decision.

## Date

2026-12-19

## Sources

All accessed 2026-12-19. Community and vendor pages, not peer-reviewed; none is legal advice.

1. GitHub DMCA notices by Abbott: [2019-11-08](https://github.com/github/dmca/blob/master/2019/11/2019-11-08-abbott.md) ("Libre2-patched-App"), [2019-11-12](https://github.com/github/dmca/blob/master/2019/11/2019-11-12-abbott.md) ("LibreOOPAlgorithm" APK download scripts), [2023-01-03](https://github.com/github/dmca/blob/master/2023/01/2023-01-03-abbott.md) ("FreeStyle-Libre-3-patch").
2. Diabettech: [Patching LibreLink for Libre2 – clearing the FUD](https://www.diabettech.com/patching-librelink-for-libre2-clearing-the-fud/) (2019) and [Abbott's Takedown Shakedown](https://www.diabettech.com/abbotts-takedown-shakedown-no-libre-no-more/) (2024).
3. Flameeyes: [FreeStyle Libre 2 encrypted protocol notes](https://flameeyes.blog/2020/01/30/freestyle-libre-2-encrypted-protocol-notes/) (2020) and [And Finally, FreeStyle Libre 2 Support](https://flameeyes.blog/2023/08/27/and-finally-freestyle-libre-2-support/) (2023, the reader device, keys in a separate `freestyle-keys` package).
4. DiaBLE forks: [SimonXuku/DiaBLE3](https://github.com/SimonXuku/DiaBLE3), [xkevin190/DiaBLE](https://github.com/xkevin190/DiaBLE) (NFC and BLE exploration; Gen2 variants not reversed).
5. Juggluco: [j-kaltes/Juggluco](https://github.com/j-kaltes/Juggluco) (GPL-3.0; README on Libre 2 scanning, LibreLink after a Juggluco scan, native algorithm libraries) and [SourceForge page](https://sourceforge.net/projects/juggluco/).
6. AndroidAPS: [Freestyle Libre 2 and 2+](https://androidaps.readthedocs.io/en/latest/CompatibleCgms/Libre2.html) and [FSL 2 with OOP2 in xDrip+](https://androidaps.readthedocs.io/en/3.3/CompatibleCgms/Libre2MinimalL00per.html).
7. xDrip+ documentation (archived since; the search index still shows the OOP2 version table and the "Libre 2 EU only" direct-connection note): [OOP](https://xdrip.readthedocs.io/en/latest/use/OOP), [Libre 2 direct](https://xdrip.readthedocs.io/en/latest/troubleshoot/libre2direct), [calibration](https://xdrip.readthedocs.io/en/latest/calibrate/calibrate/).
8. LoopKit: [CGM FAQs](https://loopkit.github.io/loopdocs/faqs/cgm-faqs) and [Compatible CGM](https://loopkit.github.io/loopdocs/build/cgm) (LibreTransmitter: EU Libre 2 and 2 Plus, not US).
9. Abbott: [FreeStyle UK home](https://www.freestyle.abbott/uk-en/home.html) (60-minute warm-up, reading every minute, up to 15 days for Libre 2 Plus) and the Polish home page (14-day Libre 2).
10. US Copyright Office, ninth triennial section 1201 rulemaking: [2024 Register's Recommendation](https://www.copyright.gov/1201/2024/2024_Section_1201_Registers_Recommendation.pdf) and the [2027-cycle renewal petition for medical device data](https://www.copyright.gov/1201/2027/petitions/renewal/Renewal-Pet-Medical-Device-Data-Coalition-of-Medical-Device-Patients-and-Researchers.pdf).
11. EU: [Directive 2009/24/EC](https://eur-lex.europa.eu/eli/dir/2009/24/oj) Article 6 (decompilation for interoperability) and [Regulation (EU) 2023/2854](https://eur-lex.europa.eu/eli/reg/2023/2854/oj) (Data Act); commentary by [Taylor Wessing](https://www.taylorwessing.com/en/insights-and-events/insights/2025/01/impact-of-the-data-act-on-medical-and-health-devices) and [Matheson](https://www.matheson.com/insights/the-data-act-access-by-design-requirement-comes-into-force-for-medical-devices/).
12. ddiary: [Research 0002](0002-store-editions-mdr.md) (MDR class and GPL notes for Level F), [D56](../journal.md) (the owner's current Libre 2 setup).
13. The owner's private diapilot repository (the local companion), read by the lead on 2026-12-19 at the owner's request: its Libre 2 path notes, its xDrip+ source study, and its NFC, BLE, OOP2-bridge, FRAM, patch-info, and calibration code. Private; nothing from it is copied here.

## Findings

### 1. Technically feasible, proven by several community apps

- Juggluco (Android, GPL-3.0), xDrip+ with the OOP2 helper (Android), LibreTransmitter in Loop (iOS), and DiaBLE (iOS, exploratory) read European Libre 2 sensors over BLE after an NFC scan by the same app (sources 4–8). The owner already reads a Libre 2 daily this way (D56, `observation` 2026-12-10).
- Flow common to them: the app scans the sensor by NFC (ISO 15693 / NFC-V), which activates it and enables BLE streaming bound to that app; afterwards the sensor sends an encrypted packet about every minute over BLE, and NFC still reads the sensor's history (sources 5, 6, 9). AndroidAPS documents up to 8 hours of backfill (source 6).
- Lifecycle (vendor): 60-minute warm-up, readings every minute, Libre 2 about 14 days, Libre 2 Plus up to 15 days (source 9). Grace period and failure codes were not found in vendor pages and stay open for T11.16.

### 2. The hard part is not the radio, it is the decryption and the glucose algorithm

- BLE and NFC payloads are encrypted. Community decryption exists, but its keys and algorithm were obtained by reverse engineering Abbott software or by dumping sensor memory (sources 3, 4). DiaBLE states that the Gen2 protocols of Libre 2 Sense / US / CA / AU are still not reversed (source 4).
- Decrypted data are raw sensor values, not glucose. Turning them into glucose uses either Abbott's own algorithm, or the app's own calibration:
  - **OOP2** is a separate, closed-source helper app (not on GitHub) that xDrip+ calls to decrypt and convert European Libre 2 / 2 Plus and Libre US 14-day data (sources 6, 7). Its provenance is not documented; it is presumed to wrap Abbott-derived code.
  - **Juggluco** builds with native algorithm libraries taken from its own release APK (for example `libcalibrat2.so`), not from source (source 5); their origin is not stated.
  - **The "patched LibreLink" route** is Abbott's own app modified; xDrip+ notes it uses an old version of Abbott's algorithm and rarely works above Android 12 (source 7).
  - **Own calibration** (xDrip+ "native" mode, DiaBLE's temperature-based calibration derived from an old LibreLink) needs fingerstick calibration and gives accuracy the community itself calls lower (sources 4, 7). This is the Glucometer Calibration epic's territory.

### 3. Intellectual property: real takedown precedent in public repositories

- Abbott filed GitHub DMCA notices in 2019 against a patched-LibreLink project (copyright derivative work plus a DMCA 1201 anti-circumvention theory), the same year against scripts that downloaded the LibreLink APK, and in 2023 against a Libre 3 patch (source 1). In 2024 its brand-protection agent removed European Facebook user groups (source 2). The notices targeted Abbott's own software, modified or redistributed, not independent code; no notice against an independent clean-room reader was found, but none of the precedents is reassuring for keys or algorithms lifted from Abbott binaries.
- EU law gives some room: Article 6 of Directive 2009/24/EC allows decompilation without authorisation when indispensable for interoperability, by a person entitled to use the program, limited to the necessary parts, and the information may not be passed on except where necessary for interoperability (sources 2, 11). Publishing extracted keys in a public repository goes past "for one's own interoperability". The Data Act, applicable since 12 September 2025, gives users a right to the data their connected product generates, including CGM devices per commentators (source 11); it is a right to ask the data holder, not a licence to break encryption.
- US: the section 1201 exemptions cover medical device data access only for narrow purposes (diagnosis, repair, and patient access with limits); a 2027-cycle renewal petition is pending (source 10). ddiary is EU-based, so this is context only.
- **Licensing:** the ddiary repository is public with no licence file (all rights reserved). Juggluco and xDrip+ are GPL-3.0, so copying their code would force GPL on the `full` app and conflict with the clean ownership rule for Level A ([Research 0002](0002-store-editions-mdr.md)). Reading GPL code to understand a protocol is not copying it, but a clean-room record would be needed.
- **MDR:** direct sensor reading and conversion to glucose is Level F, class IIb or higher if placed on the market ([Research 0002](0002-store-editions-mdr.md)). Personal use only; the `full` edition is never distributed as a product.

### 4. Coexistence with LibreLink and the companion

- After another app enables BLE streaming, LibreLink can only scan the sensor; its Bluetooth alarms stop for that sensor (source 5; AndroidAPS and forum reports agree). Two apps can receive European Libre 2 values at once but with connection problems (source 5).
- For ddiary this means one owner of the sensor at a time: if ddiary reads the sensor, the companion (and its alarms) stops getting BLE data for that sensor, and ddiary becomes the alarm source. That ties direct reading to the alerts work (now in the Forecast, What-if & Predictive Alerts epic, [D190](../journal.md)).

### 5. Regional variants and churn

- Community direct BLE support is European Libre 2 and 2 Plus only; US, AU, and other Gen2 variants are not supported by xDrip+ or Loop (sources 6, 8). Juggluco lists Libre 2/2+/3/3+ without a region limit (source 5).
- Libre 2 Plus reports are mixed (OOP2 worked well on Libre 2 and badly on 2 Plus for some users; anecdotal, source 6). Libre 3 uses a different, stronger protocol and is out of scope.

### 6. The owner's companion already reads the sensor directly

The local companion is the owner's own private app (diapilot, source 13), and it already owns the sensor:

- **Own NFC:** NfcV FRAM read (43 blocks, 344 bytes), patch info, enable-streaming command, serial decode, CRC16 and sensor state parsing; history backfill from the sensor's ~8-hour FRAM.
- **Own BLE:** its own GATT connection with a login on connect, a 46-byte packet every minute, a watchdog and reconnect logic, in a `specialUse` foreground service with exact alarms and boot start; field-proven since 2026-07-10 (`observation` recorded in that repository).
- **Crypto stays in OOP2:** the unlock payloads, packet decryption, and FRAM decryption go to the closed OOP2 helper over xDrip+'s broadcast contract (an IPC boundary, no Abbott code in the app). The xDrip+ source itself has no Libre 2 crypto; it delegates to OOP2 too.
- **Glucose scale:** the decoded minute stream is on its own scale; the app fits it to the calibrated five-minute series and corrects it with fingerstick checks (a persistent per-sensor fit plus a decaying offset, with a guard against checks taken while glucose moves fast). The local events API serves only that calibrated five-minute series, not the minute stream.
- **Variant churn is real:** new EU Libre 2 sensors of series 303 (2026-12) carry a patch-info byte the current OOP2 does not know; the app maps it the way LoopKit's LibreTransmitter did, and a CRC rejects a wrong decryption.
- **Licensing:** its NFC and packet parsers are ported from xDrip+ (GPL-3.0, with attribution); the repository is private and has no licence. Copying them into the public ddiary repository would bring GPL with them.
- **Planned next stage there:** own crypto from open GPL sources (Juggluco's C implementation), validated bit-exact against logged OOP2 encrypted/decoded pairs before OOP2 is retired; glucose by its own meter calibration, without Abbott's factory algorithm.

### Options for the owner

| Option | What | Risk | Effort |
| :--- | :--- | :--- | :--- |
| A. Keep the companion | No direct reading; Libre 2 stays behind the local companion (EP03 path), Calibration later works on companion data | none new | none |
| B. Private direct module | `:cgm-direct` and any keys or algorithm live outside the public repository (a private repository or local-only module wired into `:app-full`); the public repository holds only the port and the Level F boundary | IP exposure limited to personal use (Article 6, own device); no publication | high: own NFC, BLE, decryption, and calibration |
| C. Public clean-room module | Everything in the public repository, own code, keys obtained from the user's own sensor at runtime, glucose by own fingerstick calibration | takedown risk for anything derived from Abbott binaries; needs a licence decision first | highest |
| D. Bridge to a community app | Read Juggluco's or xDrip+'s local broadcast or web server as another Level A source (they already decrypt; the exact interface is still to verify) | low for ddiary; depends on their closed or GPL helpers | low: an `:ingest:*` adapter |

**Owner decision ([D191](../journal.md)):** keep OOP2 as the decryptor and build `:cgm-direct` in this repository, on the owner's own working path. The earlier draft put the module in a private repository; with OOP2 kept, ddiary holds no keys or decryption, so its risk matches xDrip+'s public OOP2 bridge, and only a later own crypto would need that question again.

**Plan:**

1. Until ddiary takes the sensor, the companion keeps it and ddiary reads the calibrated five-minute series through the local events API (option A, already working).
2. The direct reader moves from the companion into `:cgm-direct` in this repository (`full` only): NFC, BLE, parsers, and the OOP2 bridge, with no keys or decryption. Its licence is an ADR decision before code: GPL-3.0 for the module (needed if code is ported from xDrip+ or the companion) or a clean rewrite from public protocol descriptions; `:app-store` and Level A never depend on it. The OOP2 replies are untrusted input: check the sender package and the CRC (threat model update with the ADR).
3. Own crypto replacing OOP2 is a fallback only, if OOP2 breaks or disappears, decided then.
4. The glucose scale comes from the Glucometer Calibration epic (next in priority), designed in the public repository from the owner's own calibration rules, not from GPL code.
5. Switch-over happens once: when ddiary takes the sensor, the companion stops reading it ([D122](../journal.md)); only one app owns the BLE connection.

D (reading Juggluco or xDrip+) is unnecessary while the owner's companion already decodes the sensor; C stays not recommended.

## Confidence and caveats

- **Confidence:** high that direct reading works for European Libre 2 (several independent apps and the owner's own companion since 2026-07-10); medium on 2 Plus reliability; low on the provenance of OOP2 and Juggluco's native libraries (not documented by their authors).
- **Not verified:** characteristic UUIDs, NFC command bytes, packet layout, grace period, and error codes; these are the next research step only after a go decision, by reading published sources, never by copying GPL code or extracting keys from Abbott apps.
- **Legal:** this is not legal advice. Before option B or C the owner should get a short legal opinion (EU, Article 6 and Data Act) or accept the risk explicitly.
- **Expiry:** sensor firmware and vendor apps change; recheck before implementation. The owner currently wears EU Libre 2 sensors (series 303 since 2026-12), read by the companion with OOP2.

## Used by

- [Later: Direct CGM (Libre 2)](../epics.md#later-direct-cgm-libre-2) go / no-go decision.
- [T11.13](../tasks/C11/T11.13-research-libre2-nfc-activation-and-readout.md)–[T11.18](../tasks/C11/T11.18-research-libre2-regional-variants.md) (first look; byte-level notes follow a go decision), [T11.19](../tasks/C11/T11.19-spec-direct-cgm.md).
