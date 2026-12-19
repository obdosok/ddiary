# 0007 — NovoPen 6 / Echo Plus NFC Reading: Protocol, Licensing, and Store Feasibility

## Question

Can ddiary read the dose history of NovoPen 6 / NovoPen Echo Plus smart insulin pens over phone NFC in Level A (`store` + `full`), which public sources describe the protocol and under which licences, how do pens record priming (air) shots, which Android NFC constraints apply (also next to the Libre 2 reader in `full`), and what do store policy and EU rules say about a dose log? This is the research task [T06.7](../tasks/C06/T06.7-research-novopen-nfc-protocol.md) of the [NFC Smart Pen](../epics.md#later-nfc-smart-pen) epic; it unblocks [T06.6](../tasks/C06/T06.6-platform-nfc-pen-adapter.md) and [T04.2](../tasks/C04/T04.2-nfc-pen-import-and-default-site.md).

## Date

2026-12-19

## Sources

All accessed 2026-12-19; dates are the page's or the last commit's. Community code and vendor pages, not peer-reviewed; nothing here is legal advice.

1. xDrip+ OpenNov module (author JamOrHam), [NightscoutFoundation/xDrip `insulin/opennov`](https://github.com/NightscoutFoundation/xDrip/tree/master/app/src/main/java/com/eveningoutpost/dexdrip/insulin/opennov) — GPL-3.0; first commit 2022-04-11, last module change 2023-04-21. Its NFC multiplexer: [NFControl.java](https://github.com/NightscoutFoundation/xDrip/blob/master/app/src/main/java/com/eveningoutpost/dexdrip/nfc/NFControl.java), `TagMultiplexer.java` (2023-04-20).
2. xDrip+ issues [#1754](https://github.com/NightscoutFoundation/xDrip/issues/1754) (2021-06 to 2022-04, Novo Nordisk's reply quoted) and [#2074](https://github.com/NightscoutFoundation/xDrip/issues/2074) (2022, tester reports).
3. [lcacheux/nov-open-reader](https://github.com/lcacheux/nov-open-reader) (`nvplib-core`, `nvplib-nfc`) — Apache-2.0, Kotlin Multiplatform, last commit 2026-02-08; [Maven `net.cacheux.nvplib`](https://repo1.maven.org/maven2/net/cacheux/nvplib/nvplib-core/) 0.2.0 (2025-12-20); README credits the xDrip+ implementation.
4. Derived projects: [jcsawyer/Jc.OpenNov](https://github.com/jcsawyer/Jc.OpenNov) (MIT, .NET, derived from source 3, 2026-12-16), [AidanC54/DiaTonomy](https://github.com/AidanC54/DiaTonomy) (MIT, 2026-07-29), [j-kaltes/Juggluco](https://github.com/j-kaltes/Juggluco) (GPL-3.0, carries a copy of the OpenNov classes, 2026-11-15), [TopScrech/Glucosy](https://github.com/TopScrech/Glucosy) (AGPL-3.0, iOS, not inspected).
5. Standards: [IEEE 11073-20601-2022](https://standards.ieee.org/ieee/11073-20601/11104/) (paywalled, about USD 225–CHF 227), [ISO/IEEE 11073-10472-2024 preview](https://webstore.ansi.org/preview-pages/ISO/preview_ISO+IEEE+11073-10472-2024.pdf) (medication monitor specialization), [NFC Forum PHDC 1.2](https://nfc-forum.org/build/specifications/personal-health-device-communication-technical-specification/) (purchase), NFC Forum Type 4 Tag (public descriptions in the Android and vendor documentation).
6. Novo Nordisk: [NovoPen apps](https://www.novonordisk.com/novopenapps) (official partner apps), [NovoPen 6 FAQ (AU)](https://www.novonordisk.com.au/patients/novopen-6/faq.html) and [user guide (AU)](https://www.novonordisk.com.au/content/dam/nncorp/au/en/pdfs/au-novo-pen-6-user-guide.pdf), [partner datasheet](https://digitalpartnerships.novonordisk.com/content/dam/nndevportal/partner-platform/landing-page/solutions/NovoPen-6-and-NovoPen-Echo-Plus.pdf) (2025-06-10); the partner portal's access page returned 404 (search snippet only).
7. Android: [`NfcAdapter`](https://developer.android.com/reference/android/nfc/NfcAdapter) (reader mode, `FLAG_READER_SKIP_NDEF_CHECK`, presence-check delay) and [`IsoDep`](https://developer.android.com/reference/android/nfc/tech/IsoDep).
8. Pen placement: [Dexcom ONE+ FAQ on pen connection](https://www.dexcom.com/en-ie/faqs/what-should-i-do-if-my-dexcom-one-plus-app-is-showing-a-connection-interrupted-error).
9. Google Play [Health Content and Services policy](https://support.google.com/googleplay/android-developer/answer/16679511) and the EU medical-device label notice (search summary only).
10. [MDCG 2019-11 Rev.1](https://health.ec.europa.eu/document/download/b45335c5-1679-4c71-a91c-fc7a4d37f12b_en) (qualification of medical device software, revised 2025-06); Directive 2009/24/EC Articles 5(3) and 6 (secondary summary; the EUR-Lex fetch failed this session, see [research 0006](0006-libre2-direct-reading-feasibility.md) source 11).
11. ddiary: [research 0002](0002-store-editions-mdr.md) (editions and MDR), [research 0006](0006-libre2-direct-reading-feasibility.md) (Libre 2 NFC on the same phone).
12. The owner's private companion app (diapilot), read by the lead on 2026-12-19 with the owner's permission: its pen scanner, dose saver, protocol package and their commit history. Private; nothing from it is copied here.

## Findings

### 1. Protocol stack (public facts, no code)

- **Transport:** ISO-DEP over NFC-A (Android `IsoDep`). The pen presents an NFC Forum Type 4 Tag: select the NDEF tag application (AID `D2760000850101`), the capability container file `E103` (gives the maximum read and write sizes), then the NDEF file `E104`; data moves by READ BINARY and UPDATE BINARY (sources 1, 3).
- **Framing:** the "NDEF file" is a live channel, not a static message: each turn is one NDEF well-known record of type `PHD` (NFC Forum PHDC) with a sequence nibble, carrying one IEEE 11073-20601 APDU; the reader acknowledges each pen record and numbers its own (sources 1, 3, 5).
- **Session:** association request and response, configuration report and accept, a GET of the device's attributes (model, serial from the production specification, firmware, relative time), PM-store segment info, a trigger of segment data transfer per segment, segment data event reports carrying the dose entries, then release (sources 1, 3). The device type in captured traffic decodes to the 11073-10472 medication monitor specialization (`unverified` inference, source 5).
- **Dose entry:** three big-endian 32-bit values: relative time (seconds on the pen's counter), units (an 11073 FLOAT; when the upper half is `0xFF00`, units = lower 16 bits / 10, so Echo Plus half units are exact), and a status flags word; the value `0x08000000` marks a valid dose in both open implementations, other flag values are undocumented (sources 1, 3). A `65535` units sentinel occurs and must be rejected (source 3, issue #14).
- **Time:** the pen has no wall clock, only a seconds counter. The dose's instant is the scan time minus (the pen's current relative time minus the dose's relative time); accuracy depends on the phone's clock at scan time, so the pen's display time is irrelevant. Counter reset behaviour (battery is not replaceable, at least 4 years, source 6) is `unverified`.
- **Memory and identity:** the pen keeps the last 800 doses including flow checks (source 6). A stable dose identity is pen serial + relative time + units; xDrip+ imports only doses of the last 7 days and rejects doses older than 12 months (source 1).

### 2. Priming (air shots) are not marked by the pen

- The pen stores a flow check ("air shot") as an ordinary dose; nothing in the record tells them apart (sources 1, 3, 6).
- Community heuristics: xDrip+ treats a dose of at most X U followed within Y minutes by a larger dose of the same pen as priming (off by default, user-set); nov-open-reader groups doses within 1 minute and hides the first dose of at most 2 U in the group (sources 1, 3); the owner's companion flags a dose of at most 2 U followed within 2 minutes by a larger one (source 12).
- ddiary's spec 3.1.3 rule today looks for **0.5–1 U** before a main dose of at least 2 U. The community thresholds (up to 2 U) and Novo's user guide flow-check step (the guide's exact flow-check size is `unverified` this session) suggest a typical air shot of 2 U would escape the current range (`research`, sources 1, 3, 6). The rule's numbers are a domain decision for the owner (spec 10.5 is still open).

### 3. Licensing and reuse

| Source | Licence | Provenance | Reuse in Level A |
| :--- | :--- | :--- | :--- |
| xDrip+ OpenNov (source 1) | GPL-3.0 | reverse engineered by its author; Novo declined to cooperate (source 2) | no: copying makes `:app-store` GPL-3.0 |
| Owner's companion `pen/` package (source 12) | private, no licence; its own header calls it a Kotlin port of OpenNov "with structural changes but no clean-room pretense" | derivative of GPL-3.0 code | no: same as OpenNov |
| nov-open-reader / `nvplib` (source 3) | Apache-2.0 | credits OpenNov as "very helpful"; whether it is an independent implementation is not stated | possible as a dependency (new group, owner approval D132), with a provenance risk |
| Novo Nordisk partner SDK (source 6) | proprietary, signed agreements | official | not available: access for companies and solutions "governed by regulatory authorities" (source 2) |
| Standards (source 5) | paid documents | official | facts may be used; the texts may not be copied |

- Protocol facts (byte layouts, command order, constants) are not copyrightable expression; code is. A **clean implementation** written in ddiary from the protocol description in this note, by a developer agent that is never given xDrip+, Juggluco, nvplib or the companion's code, keeps Level A free of GPL. Test vectors are built from the described structures (synthetic serials and doses), never copied from other projects' captures; a real capture from the owner's own pen may be used locally for acceptance and is never committed (health data).
- The repository has no licence file (all rights reserved); this choice keeps every licence option open.
- EU: Article 5(3) of Directive 2009/24/EC allows observing and testing a program, and Article 6 allows decompilation for interoperability under strict conditions; Novo's gated specification may count as "readily available" information and weaken an Article 6 argument (source 10, `unverified` this session). ddiary does not decompile anything; it implements a documented-by-community wire protocol.

### 4. Android NFC constraints

- **Reader mode** (`enableReaderMode`, API 19+) works only while an Activity is resumed; with `FLAG_READER_SKIP_NDEF_CHECK` Android does not try to read the PHDC "NDEF" channel itself, which would break the session (source 7). Both open readers use reader mode, not manifest intent filters (sources 1, 3).
- **Pen and Libre in one app:** xDrip+ enables one reader-mode callback with NFC-A for the pen and NFC-V when a Libre sensor is in use, and dispatches by tag technology (`IsoDep` to the pen, `NfcV` to Libre) under a lock, with about 4 s between pen reads (source 1). The owner's companion does the same in its main activity (source 12). This fits `:app-full`, which will hold both `:platform:nfc-pen` and `:cgm-direct`.
- **IsoDep:** connect and transceive off the main thread; one tag technology connected at a time; timeouts reset on close (about 1 s for selects, 3 s for link reads in source 1); short APDUs of at most 255 bytes, writes sized from the capability container (sources 1, 7).
- **Scan time and placement:** a full log can take more than 10 s; the pen is held flat at the phone's NFC spot (it differs by phone model), without a case, with the dose counter at 0, and kept still (source 8); testers saw failures when the pen moved and in some app updates (source 2). The reader must be resumable: an interrupted session writes nothing, and the next tap starts a new one.
- **Manifest:** `android.permission.NFC` (a normal permission) and `uses-feature android.hardware.nfc` with `required="false"` so phones without NFC can still install the app (standard, not re-verified this session).

### 5. Store policy and regulation (not legal advice)

- **Google Play:** every app fills the Health apps declaration; an app that is not a medical device says so in its description, has a privacy policy, and states hardware compatibility when it uses external hardware (source 9). Health Connect is not required for this feature. The store listing may name NovoPen only to say it is compatible, with a "not developed or endorsed by Novo Nordisk" note, as source 3 does (Novo trademark guidelines not found).
- **EU MDR:** software that only stores, archives, communicates and simply searches data is not medical device software (MDCG 2019-11 step 3); software that drives a device or feeds therapy decisions can be (steps 2, 4). A pen log with no calculation fits Level A's existing reading ([research 0002](0002-store-editions-mdr.md)); the air-shot flag excludes doses from Level F calculations only, and in `store` it is a display flag the user can change. A professional opinion is still needed before a public store release (already a precondition in research 0002).
- **Novo's position:** it supports only regulated partners (source 2); a store app reading the pen is unofficial interoperability with a commercial-relationship risk but no takedown precedent found (contrast Abbott's DMCA notices in [research 0006](0006-libre2-direct-reading-feasibility.md)).

### 6. How the owner's companion does it (source 12)

- A pure protocol package (Type 4 select/read/update codecs, PHD frame layer, 11073 message types, a manager state machine; about 1,100 lines) tested against conversation bytes captured by the OpenNov project, plus an Android `IsoDep` scanner and a dose saver.
- Reader mode while its main activity is visible, one callback dispatching `NfcV` to Libre and everything else to the pen.
- Saving: a per-dose identity of serial + pen-relative time + units remembered in its own table; a cross-source check that skips a pen dose when the same units already exist within ±3 minutes (its xDrip+ sync); priming as in section 2; all pen doses imported as bolus (no pen-to-insulin mapping).
- In use on the owner's phone since 2026-07-09 (`observation` recorded in that repository); its doses already reach ddiary through the local companion events API as `local_companion` insulin events, without the pen serial.

### Options for the owner

| Option | What | Licence risk | Effort |
| :--- | :--- | :--- | :--- |
| A. Clean implementation (recommended) | `:platform:nfc-pen` written in ddiary from this note's protocol description; synthetic test vectors; developers never see GPL or nvplib code | low | about 800–1,000 lines of main code over two PRs |
| B. `nvplib` dependency | Apache-2.0 KMP library from Maven behind the pen adapter | medium (provenance unclear, single maintainer); new dependency group needs the owner (D132) | small |
| C. GPL module | port the companion's or xDrip+'s code | high: `:app-store` becomes GPL-3.0 | small |
| D. Companion only | keep reading the pen in the companion; ddiary imports its doses (already works) | none | none, but `store` users without the companion get no pen reading |

## Confidence and caveats

- The protocol description rests on two open implementations that share one origin (OpenNov); there is no public specification. Pen firmware variants other than the one seen in captures ("01.08.00") are unknown, and multi-segment PM-stores are logged as unusual by xDrip+.
- Flag meanings other than the valid-dose value, counter reset behaviour, and the serial format are `unverified`; the adapter must reject what it does not understand rather than guess.
- The air-shot thresholds are heuristics, not pen data; a wrong flag hides a real dose from Level F calculations, so the flag stays visible and user-changeable.
- Store and MDR notes are a first look, not legal advice; the store edition is not published yet.
- Expiry: Novo may change firmware or the partner programme; re-check the open projects before each release.

## Used by

- [T06.7](../tasks/C06/T06.7-research-novopen-nfc-protocol.md) (this research), and the NFC Smart Pen epic planning: [T06.6](../tasks/C06/T06.6-platform-nfc-pen-adapter.md), [T04.2](../tasks/C04/T04.2-nfc-pen-import-and-default-site.md), [T04.3](../tasks/C04/T04.3-air-shot-detection-and-override.md), [spec 3.1.2–3.1.3](../spec.md#312-reading-smart-insulin-pens-via-nfc-level-a-mandatory-feature), [spec 10.5](../spec.md#10-open-questions-for-the-next-iteration).
