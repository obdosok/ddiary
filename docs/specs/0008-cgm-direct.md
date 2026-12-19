# Module Spec: `:cgm-direct` — FreeStyle Libre 2 Direct Reading

Level F Android module, `full` only (`com.ddiary.cgmdirect`). See [docs/spec.md 2.1](../spec.md#21-glucose-data-sources-mixed-levels-a-f), [ADR 0011](../adr/0011-direct-libre2-reading-with-oop2.md), and [docs/architecture.md 3.3](../architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path).

This spec is the clean-room record of ADR 0011 Section 1: it states interface facts in our own words. Developers implement from it alone.

## Why

- Read the owner's EU Libre 2 sensor in `full` without the local companion: NFC readout and stream enabling, the BLE minute stream, decryption by the external OOP2 app, and the sensor lifecycle.

## Public Types & Entrypoints

- `DirectCgmEvent` (sealed): `SensorScanned(serial, family, state, sensorAgeMinutes, captureTime)`, `MinuteReading(serial, sensorMinute, time, factoryMgDl)`, `Backfill(serial, readings)`, `LinkState(serial, status, lastPacketTime)`, `Refused(reason)`.
- `Libre2Reader`: `canRead(tag)` (`NfcV` in the tech list) and `read(tag)`, called from the app shell's reader-mode switch on its binder thread.
- `Libre2Stream`: the long-lived BLE session behind plain entry points (`start(scope)`, `onTick()`, stop on scope cancellation); the `BackgroundJob` adapter of ADR 0009 lives in `:app-full` (T11.23). It starts only with `BLUETOOTH_CONNECT` granted and stored transport state (the 1-minute tick retries the start and runs timers that came due during Doze), runs the machine's 20 s watchdog in the service scope and holds a wake lock of at most 60 s for connection setup through its own wake-lock port (the adapter backs it with `BoundedWakeLock`). It emits `MinuteReading` per decoded packet and `LinkState` per machine status; `SensorTransport` also keeps the tag ID, the patch info, the connection index of its first unlock buffer and the anchor of the last accepted NFC scan (age and capture time), so the stream can ask OOP2 for fresh buffers and date packets.
- `Oop2Bridge`: the three request/reply pairs below, with the trust checks of ADR 0011 Section 4.
- Pure, JVM-tested parts: `PatchInfo` (family, region, OOP2 routing), `FramImage` (CRCs, state, age, trend and history rings), `SensorSerial` (UID to serial), `PacketAssembler`, `BleSessionMachine`, `SensorLifecycle`.

## Behavior & Invariants

### NFC (ISO 15693, Android `NfcV`)

1. **Patch info:** flags `0x02`, custom command `0xA1`, then the manufacturer code (byte 6 of the tag ID as Android reports it, least significant byte first; `0x07`); the reply's first byte is a status byte, the next 6 bytes are the patch info.
2. **FRAM:** 43 blocks of 8 bytes (344 bytes), read with the multi-block read command (`0x23`) in chunks; the image is encrypted on Libre 2 and goes to OOP2 for decryption.
3. **Serial:** tag ID bytes 5 down to 0 (most significant first) form 48 bits, padded with zero bits to 50; each 5-bit group, most significant bit first, indexes the alphabet `0123456789ACDEFGHJKLMNPQRTUVWXYZ`; the serial is `0` followed by the 10 characters.
4. **Enable streaming:** the patch-info command bytes followed by the NFC unlock payload from OOP2; the reply is a status byte and the sensor's 6-byte BLE MAC in reverse order.

### Decrypted FRAM image

5. **CRC-16:** three regions — header bytes 0–23, body 24–319, footer 320–343; each region's first two bytes hold the little-endian CRC of the rest of the region (CRC-16 with the reflected polynomial `0x8408`, initial value `0xFFFF`, final bit reversal). An image with a bad CRC is rejected.
6. **State:** byte 4: `0x01` not started, `0x02` warm-up, `0x03` active, `0x04` expired, `0x05` shut down, `0x06` failed; anything else is unknown.
7. **Age:** bytes 316–317, little-endian, minutes since the sensor started.
8. **Trend ring:** 16 records of 6 bytes from byte 28, the next write index at byte 26; minute values for the last 16 minutes. **History ring:** 32 records of 6 bytes from byte 124, the next write index at byte 27; one value per 15 minutes over the last 8 hours. The newest history record belongs to minute `floor((age − 3) / 15) × 15`, because the sensor writes it a few minutes after each 15-minute boundary (reference behaviour, `observation`); each earlier record is 15 minutes older. The glucose values themselves come from OOP2's reply (below); the rings give each value its sensor minute.

### Patch info and OOP2 routing

9. Byte 2 is the family and security version (`0x30` first-generation Libre 2, `0x31` Libre 2 Plus), byte 3 the region (`0x01` EU).
10. OOP2 recognises a sensor by bytes 0–2. A first-generation EU Libre 2 (`xx xx 30 01`) whose bytes 0–2 OOP2 does not know (series 303 reports `84 0E 30 01`) is sent to OOP2 with bytes 0–1 replaced by `7F 0E`; decryption uses only bytes 4–5 and the UID, so the result is unchanged, and the CRC check rejects a wrong guess. The original patch info is kept everywhere else. Other families and regions are passed unchanged and refused if OOP2 refuses them.

### OOP2 broadcast contract

11. Package `com.hg4.oopalgorithm.oopalgorithm2`; every request carries our process id as `com.eveningoutpost.dexdrip.Extras.LIBRE_RAW_ID`, the patch UID and patch info extras, and `FLAG_INCLUDE_STOPPED_PACKAGES`.
    - **FRAM decode:** action `com.eveningoutpost.dexdrip.LIBRE_DATA` (FRAM, capture time, serial) -> `com.eveningoutpost.dexdrip.OOP2_DECODE_FARM_RESULT`.
    - **Streaming credentials:** `com.eveningoutpost.dexdrip.BLUETOOTH_ENABLE` (connection index, buffer count 2000) -> `com.eveningoutpost.dexdrip.OOP2_BLUETOOTH_ENABLE_RESULT` with the NFC unlock payload, the BLE login buffer and an array of per-connection login buffers.
    - **BLE decode:** `com.eveningoutpost.dexdrip.LIBRE_BLE_DATA` (the 46-byte packet) -> `com.eveningoutpost.dexdrip.OOP2_DECODE_BLE_RESULT`.
12. Replies carry a string extra `json` with `ROW_ID` (the echoed process id), `DecodedBuffer` (base64), and the glucose arrays `TrendBg` and `HistoricBg` in mg/dL (factory scale), both newest first: element `i` belongs to the `i`-th newest record of its ring (trend minute `age − i`, history minute `newest − 15·i`), whatever the ring's write index (owner's phone, 2026-12-19, D231). A request without a valid reply within 12 seconds is a timeout.
    - **Reply checks (ADR 0011 Section 4):** a reply counts only while its request is pending (the receiver exists only then); `ROW_ID` equals our process id; the decoded buffer is 344 bytes with valid CRCs and ring indexes; the image's sensor age never runs backwards from the previous accepted scan of the same serial and grows at most at real-time pace plus 5 minutes (without a previous scan it is within 16 days); every glucose value of a reading-emitting phase is within the Level A plausible range. A failed check drops the reply, logs its code once (`cgm_direct.reply_*`) and keeps waiting; a missing decoded buffer with a valid `ROW_ID` is OOP2 declining (`Oop2Refused`); at the timeout the result is `Timeout`, or `CorruptImage` if a content check had failed. One request runs at a time (`Busy`).
    - **Request extras:** FRAM decode: `com.eveningoutpost.dexdrip.Extras.DATA_BUFFER` (the encrypted FRAM), `com.eveningoutpost.dexdrip.Extras.TIMESTAMP` (capture time, epoch ms), `com.eveningoutpost.dexdrip.Extras.LIBRE_SN` and `TagId` (the serial), `com.eveningoutpost.dexdrip.Extras.LIBRE_PATCH_UID_BUFFER` (tag ID), `com.eveningoutpost.dexdrip.Extras.LIBRE_PATCH_INFO_BUFFER` (patch info routed by item 10), `com.eveningoutpost.dexdrip.Extras.LIBRE_RAW_ID`. Streaming credentials: the UID and patch-info extras, `EnableTime` (int, 42), `ConnectionIndex` (int), `BtUnlockBufferCount` (int, 2000), `com.eveningoutpost.dexdrip.Extras.LIBRE_RAW_ID`. BLE decode (T11.34): `com.eveningoutpost.dexdrip.Extras.DATA_BUFFER` (the 46-byte packet), `com.eveningoutpost.dexdrip.Extras.TIMESTAMP`, `com.eveningoutpost.dexdrip.Extras.LIBRE_PATCH_UID_BUFFER`, `com.eveningoutpost.dexdrip.Extras.LIBRE_RAW_ID`.
    - **Reply fields:** FRAM decode: `ROW_ID`, `DecodedBuffer` (base64), `TrendBg`, `HistoricBg`, optionally `com.eveningoutpost.dexdrip.Extras.TIMESTAMP`. Streaming credentials: `ROW_ID`, `NfcUnlockBuffer` (base64), `BtUnlockBuffer` (base64, login for the requested index), `BtUnlockBufferArray` (base64 strings, one per following index), `DeviceName` (default `ABBOTT`). OOP2 sends no serial echo; the serial is bound by the single pending request and the image checks.
    - **Transport and pin:** the signing-certificate digest is pinned on first use (`Oop2Pin`); a change gives `Oop2Trust.SignatureChanged` and `Refused(Oop2SignatureChanged)` until `trustCurrent()` (UI: T10.42). MAC, connection index and unlock buffers are kept by `SensorTransportStore` (`FileSensorTransportStore` in `noBackupFilesDir`).
    - **BLE decode reply:** same shape as the FRAM decode reply: `ROW_ID`, `DecodedBuffer` (base64), `PatchUid`, `TrendBg`, `HistoricBg`, optionally `com.eveningoutpost.dexdrip.Extras.TIMESTAMP`. `TrendBg` is newest first: element 0 is the current minute's value in mg/dL (factory scale). The reply carries no sensor-minute field, so the sensor minute is derived from the anchor of the last accepted NFC scan of that serial (its age and capture time) plus the whole minutes elapsed to the packet's capture time, rounded to the minute; without an anchor the stream emits no readings and logs a code once. The item 12 checks apply: `ROW_ID` echo, the `TIMESTAMP` echo equal to the request's capture time when present, the derived minute never backwards from the previous accepted minute of the serial and at most real-time pace plus 5 minutes, and the Level A plausible range for the glucose. An empty `TrendBg` with our `ROW_ID` is OOP2 declining. The reading's time is the packet's capture time.
    - **Reader results:** `read(tag)` only scans (never enables streaming) and returns `SensorScanned` plus `Backfill` (reading phases) or `Refused` (`NotStarted`, `SensorFailed`, `UnsupportedSensor`, `TagReadFailed`, and the OOP2 reasons); `enableStreaming(tag)` runs after the user confirmed the takeover and returns null or the `RefusalReason`.

### BLE session

13. GATT service `0000fde3-…`, login characteristic `f001` (write), data characteristic `f002` (notify) with its client configuration descriptor `2902`; connect by the MAC from the enable-streaming reply. The elided UUID suffix is the Bluetooth base UUID (`-0000-1000-8000-00805f9b34fb`), a choice. `AndroidGattLink` only translates callbacks into `BleEvent`s and runs `BleCommand`s; after the connect callback it also starts service discovery, since the machine has no command for it.
14. The login buffer for the current connection index is written from the service-discovery callback itself, prepared before the connect (on the owner's phone the sensor dropped the link 20–50 ms after discovery, observation, [D236](../journal.md)); notifications are enabled after the login write succeeds. The sensor's counter can run ahead of or behind the stored index (another app's connections, a lost write): a connection whose login was sent but that brought no packet moves the login to the next probe offset of the stored index (0, +1 … +8, −1, −2, −3), with the shortest backoff; the first packet stores the probed index + 1 and resets the probe.
15. A packet is 46 bytes in fragments (20, 18, 8); a gap over 3 seconds discards a partial packet; the sensor repeats each packet a few seconds later and an identical packet is forwarded once.
16. Reconnect backoff 15 s, 30 s, 1 min, 2 min, 5 min (cap), reset after a session that delivered packets; after a direct connect times out, wait with `autoConnect` until the sensor advertises.
17. Watchdog every 20 s: no packet within 45 s of a connect attempt, or none for 150 s in a live session, forces a reconnect (a forced disconnect without a callback within 5 s closes the GATT); a passive `autoConnect` wait is recycled after 10 minutes. Connection setup holds a wake lock of at most 60 s.
18. Enabling streaming over NFC resets the sensor's connection counter, so every enable (first or repeated) requests credentials for connection index 1 and stores index 1 (xDrip+ and diapilot behaviour, interface fact; the earlier 0 and kept-index rule never logged in, [D236](../journal.md)). The connection index advances only after a session that delivered a packet (ADR 0011 Section 5); the unlock array is refreshed from OOP2 before it runs out: `BleSessionMachine` asks for a refresh (`RequestUnlockRefresh`, once) when 100 connection indexes or fewer remain below the unlock limit (`UNLOCK_REFRESH_MARGIN`; the spec gave no threshold, the margin is a choice), checked at each connect attempt and after each index advance; with no index left it waits in `Waiting` until the refreshed limit arrives. The index advances at the first full packet of a session (not at disconnect), so a crash mid-session cannot reuse it; duplicates and partial fragments never advance it. A packet that repeats the previous one is not forwarded but counts as link activity for the watchdog. A fragment out of order or of a wrong size resets the partial packet and is reported as a typed outcome, never an exception.

### Lifecycle

19. States (`SensorPhase`): `NotStarted`, `WarmUp` (the first 60 minutes, [vendor](../research/0006-libre2-direct-reading-feasibility.md), `research`), `Active`, `EndingSoon` (under 24 hours left), `Expired`, `Failed`, `Unknown`; the lifetime is 14 days for Libre 2 and 15 days for Libre 2 Plus (vendor, `research`). `SensorLifecycle.from(state, age, family)` gives the phase and the minutes left, with these rules: FRAM `NotStarted`, `Failed` and `Unknown` map to their phase; FRAM `Expired` or `ShutDown` map to `Expired` with zero time left; a negative age, or a running state with an unsupported family, gives `Unknown`; FRAM `WarmUp`, or `Active` under 60 minutes, gives `WarmUp`; at or over the lifetime gives `Expired`; under 24 hours left gives `EndingSoon`. Readings are emitted only in `Active` and `EndingSoon`. `SensorSessionTracker` reports a scan with a new serial as `Started` with the previous serial as ended, and the same serial as `Resumed`.

## App wiring (`:app-full`, T11.23)

Details settled while wiring ([ADR 0011 Section 6](../adr/0011-direct-libre2-reading-with-oop2.md#6-background-and-nfc-hooks)); `:app-full` adds no protocol logic.

- **NFC:** the shell's reader mode adds `FLAG_READER_NFC_V` to the pen's NFC-A flag; the router tries the Libre reader first (`NfcV`), then the pen (`IsoDep`). A tag read while a scan waits goes to that scan; with no scan waiting and no confirmed sensor (no stored transport state) it is kept for 10 s, the sensor screen opens, and its scan reads that tag; with a confirmed sensor and no scan it is ignored.
- **Scan and takeover:** a scan of a confirmed serial goes to the pipeline at once; a scan of any other serial writes nothing until **Take over and scan** enables streaming on the same tag (a tag lost in between is a `ScanFailed` and a rescan). Events of a scan are applied only when it has no `Refused`.
- **Pipeline mapping:** `SensorScanned` opens the `:data-f` session at capture time minus the sensor age (family codes `libre2`, `libre2plus`) and records the FRAM state name in `sensor_session.state`; `MinuteReading` is origin `ble`; in a `Backfill` the newest 16 sensor minutes are `nfc_trend`, the older ones `nfc_history`; `LinkState` only feeds the sensor screen. The calibration setting is always on until T10.43 (not stored).
- **Service:** the job asks for a 1-minute tick only while a sensor is stored, otherwise a day, so users without a sensor get no extra companion polls; `connectedDevice` is allowed only with `BLUETOOTH_CONNECT` (API 31+; earlier releases grant `BLUETOOTH` at install, declared up to API 30). A takeover or release starts or stops the session at once and starts the service only while "Background updates" is on. The `full` manifest also declares the OOP2 package in `<queries>` so its signature is readable.

## Constraints

- No decryption keys, no crypto code, no Abbott software; no GPL code ([ADR 0011](../adr/0011-direct-libre2-reading-with-oop2.md)).
- Depends on `:core:domain` and `:core:common` only; never on `:data-f`, `:diary` or `:core:data`.
- Logs: codes and counts only, never buffers, unlock data, MAC, serial or glucose values.
- Times: capture times are UTC instants from the injected `Clock`; a reading's time is the capture time minus the minutes between its sensor minute and the current sensor minute.

## Out of Scope

- Starting a new sensor, Libre 3, other regions, own decryption, raw counts and temperature, alarms.
