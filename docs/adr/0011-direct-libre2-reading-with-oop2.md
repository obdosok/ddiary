# ADR 0011: Direct Libre 2 Reading with the External OOP2 Decryptor (`:cgm-direct`, `:data-f`)

## Status

Proposed (2026-12-19)

## Based on research

- [Research 0006: FreeStyle Libre 2 Direct Reading](../research/0006-libre2-direct-reading-feasibility.md)
- [Research 0002: Store Editions and EU MDR](../research/0002-store-editions-mdr.md)

## Context

- The owner wants `full` to read the EU Libre 2 sensor itself instead of through the local companion, on the path the companion has run on the owner's phone since 2026-07-10: own NFC and BLE, the closed OOP2 helper app as decryptor, no keys or decryption in the app ([D191](../journal.md)).
- OOP2 gives the sensor's factory-algorithm glucose, not the user's calibrated value; the owner's meter checks have always differed from it (companion data, `observation`), so the calibrated scale comes from the Glucometer Calibration epic.
- Only one app can hold the sensor's BLE stream; when `ddiary` takes it, LibreLink and the companion lose their live values and alarms ([research 0006 Section 4](../research/0006-libre2-direct-reading-feasibility.md#4-coexistence-with-librelink-and-the-companion)).
- The companion's and xDrip+'s Libre parsers are GPL-3.0; the `ddiary` repository has no licence file. `:app-store` and Level A never depend on Level F ([ADR 0002](0002-store-and-full-editions.md)).
- `full` already has one foreground service with a hook for a long-lived BLE job ([ADR 0009](0009-background-service-and-tick.md)) and one NFC reader-mode switch per app shell (NFC pen plan).

## Decision

### 1. Licence: clean rewrite, no GPL code

- `:cgm-direct` is written from interface facts only (UUIDs, command bytes, byte offsets, CRC parameters, broadcast action and extra names), recorded in our own words in the [`:cgm-direct` module spec](../specs/0008-cgm-direct.md). The module carries the repository's licence; no GPL code is ported.
- Developer agents never open xDrip+, Juggluco, LibreTransmitter, DiaBLE or the companion's code; their prompts list only the module spec. The lead has read the companion's code and keeps from it behaviour and facts, not code structure.
- Test fixtures are synthetic buffers built in the test with our own CRC; no captured sensor data, keys or Abbott binaries enter the repository.
- Own decryption replacing OOP2 is a fallback, decided by the owner only if OOP2 breaks; it would reopen this section.

### 2. Modules and the pipeline

- `:cgm-direct` (Level F, Android, `C11`, depends on `:core:domain` and `:core:common`): NFC readout, OOP2 bridge, BLE session, FRAM and patch-info parsing, sensor lifecycle. It emits `DirectCgmEvent`s (sensor scanned, minute reading, backfill batch, link state) as a `Flow`; it knows no database and no Level A write path.
- `:data-f` (Level F, KMP, `C08`): the separate Level F SQLite file; this epic adds the sensor session and the per-minute factory reading tables only ([`:data-f` module spec](../specs/0009-data-f.md)). Calibration points and model tables come with their epics.
- `:calibration` (Level F, KMP, `C08`) owns the pipeline: `DirectCgmEvent` -> `:data-f` (every minute) -> calibration lens -> `GlucoseEntryService` (one reading per sensor minute since [D237](../journal.md); first one per 5-minute slot). In this epic the lens is the identity (factory value); the Glucometer Calibration epic adds the real one.
- `:app-full` wires the three and adds the `full` Settings screens from `:ui-full`.

### 3. Level A records

- Source `SourceId.CGM_DIRECT`, external ID `libre2:<serial>:<sensorMinute>` for every sensor minute ([D237](../journal.md)), so BLE, NFC trend and NFC history values of the same minute are one record and a backfill never duplicates.
- The factory value is labelled "Libre 2 · factory scale" wherever the source is named until a calibration lens applies (owner, [D202](../journal.md)); plausibility and `LO`/`HI` follow [spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a).
- No cross-source deduplication: when `ddiary` takes the sensor, the companion stops producing glucose, so the two sources do not overlap in time.

### 4. OOP2 trust boundary

- OOP2 is called only by explicit broadcasts with `setPackage` to its package, after checking that the package is installed and its signing-certificate SHA-256 matches the digest pinned at setup (trust on first use, shown in the setup screen; a changed digest stops the stream until the user confirms again, as source pinning in [ADR 0005](0005-local-companion-loopback-ingestion.md)).
- A reply is accepted only if: it arrives while a request of that kind is pending (receivers are registered for the request or for the active BLE session only); it echoes our process id; its decrypted buffer has the expected length and valid CRCs; its serial and capture time match the request; and every glucose value passes Level A plausibility. A rejected reply is logged once with a code, never with its content.
- Residual risk, accepted for the personal sideloaded `full` (owner, D202): Android cannot tell us the sender of OOP2's replies, so another app on the phone could forge a reply with valid CRCs; OOP2 also broadcasts its decoded results to every listener, as with xDrip+.
- Logs carry event codes and counts only: no buffers, unlock data, MAC addresses, serials or glucose values ([ADR 0008](0008-error-logging-foundation.md)).

### 5. Sensor transport state

- The BLE MAC, the connection index (the per-connection nonce) and the precomputed unlock buffers are transport state of one sensor; they stay inside `:cgm-direct` in a private no-backup file, never in a log or in `:data-f`. The serial, sensor start and lifecycle state are session data and go to `:data-f` through the pipeline.
- The connection index advances only after a connection delivered a packet; a session that was dropped before any packet retries the same index.

### 6. Background and NFC hooks

- The BLE session is a long-lived `BackgroundJob` of the single `full` foreground service, which declares `specialUse|connectedDevice` and starts `connectedDevice` only while `BLUETOOTH_CONNECT` is granted ([ADR 0009 Section 2](0009-background-service-and-tick.md#2-foreground-service-type-specialuse)). The job keeps its own link watchdog and takes bounded wake locks for connection setup through the service's helper.
- NFC goes through the app shell's single reader-mode switch: the Libre reader takes `NfcV` tags and comes first in `:app-full`. An `NfcV` tag with no confirmed sensor only opens the setup screen; streaming is enabled only after the user confirms the takeover.

### 7. Scope

- EU Libre 2 and, when OOP2 knows it, Libre 2 Plus; series 303 sensors are routed to OOP2 as described in the module spec. Libre 3, other regions and second-generation Libre 2 are refused with a clear state.
- No sensor start: a new sensor is started in LibreLink (or the reader) and then scanned in `ddiary` (owner, D202).
- No alarms: hypoglycaemia and no-data alerts belong to the Forecast, What-if and Predictive Alerts epic.

## Consequences

- **Positive:** `ddiary` holds no keys or decryption, so its exposure matches xDrip+'s public OOP2 bridge; the repository keeps one licence; Level A gets ordinary `CGM_DIRECT` records, and the calibration epic only replaces the lens.
- **Negative:** `full` depends on a closed third-party helper whose updates can break new sensor series (series 303 already needed a routing rule); until calibration lands, the values are factory values that differ from the owner's meter; while `ddiary` holds the sensor, no app raises low-glucose alarms until the alerts epic.

## Rejected Alternatives

- **GPL-3.0 for `:cgm-direct` with ported parsers:** faster to write, but mixes licences in one repository and binds `:app-full` to GPL on any distribution.
- **Own decryption now:** removes OOP2, but brings keys derived from Abbott software into a public repository ([research 0006 Section 3](../research/0006-libre2-direct-reading-feasibility.md#3-intellectual-property-real-takedown-precedent-in-public-repositories)).
- **A second foreground service for BLE:** two notifications and two lifecycles; ADR 0009 already hosts long-lived jobs.
- **Writing every minute to Level A:** first rejected (five times the rows of other sources); adopted by the owner after the first phone stream, because the shown value then lagged the sensor by up to 5 minutes ([D237](../journal.md)).
