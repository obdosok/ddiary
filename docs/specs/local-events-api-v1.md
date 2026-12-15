# Local companion events API — consumer contract (v1)

> Canonical consumer contract for the read-only local companion events API ([spec 2.1](../spec.md#21-glucose-data-sources-mixed-levels-a-f), [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md), [0005-ingestion-and-platform.md](0005-ingestion-and-platform.md)). The producer is a separate app the owner runs on the same phone (it reads the CGM sensor). It is referred to only as the "local companion app"; never name it in the repo. All example values below are synthetic.

Read-only channel: an app on the same phone reads glucose, insulin, and meal history from the local companion app. Version 1.

```
GET http://127.0.0.1:29863/api/v1/events?after=<seq>&limit=500
```

Loopback only (`127.0.0.1` and `::1`). No authentication or pairing.

---

## 1. Usage

One loop; the cursor is `seq`.

1. First request: `after=0`.
2. Take `next_after` from the response and pass it to the next request.
3. While `has_more: true`, request again immediately. When `false`, you have caught up; wait until the next poll.
4. Persist `next_after`. After a restart, continue from it.

| parameter | default | rules |
|---|---|---|
| `after` | `0` | integer ≥ 0; returns events with `seq > after` **strictly** |
| `limit` | `500` | integer 1…1000 |

Guarantees:

- events are strictly ascending by `seq`;
- `next_after` = `seq` of the last event in the page; with no events it stays equal to `after`;
- `has_more: true` means more pages follow;
- the same `after` always yields the same result;
- `seq` grows monotonically and survives producer restarts.

**`seq` is the order in which information ARRIVED at the producer, not the order of events in time.** Sensor readings arrive retroactively (one transfer replays ~15 minutes of history; an NFC scan replays hours), so an event with a larger `seq` may have been measured earlier. Use `seq` only as a cursor; build the time series from `occurred_at`.

The first full sync takes several requests: recent data arrives first, then the rest of the history.

---

## 2. Response

```json
{
  "version": 1,
  "source_id": "00000000-0000-4000-8000-000000000001",
  "next_after": 1054,
  "has_more": false,
  "events": []
}
```

`source_id` is a stable identifier of the producer installation and survives restarts. If it changes, it is a different installation: see [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md) for `ddiary`'s source-pinning policy (halt sync and require explicit user confirmation before resetting the cursor and importing).

### Common event fields

```json
{
  "seq": 1052,
  "id": "glucose:1785089820000",
  "revision": 1,
  "type": "glucose",
  "occurred_at": "2026-07-26T18:17:00.000Z",
  "received_at": "2026-07-29T13:05:33.352Z",
  "deleted": false
}
```

| field | meaning |
|---|---|
| `seq` | change number in the journal |
| `id` | stable identifier of the fact; unchanged by corrections |
| `revision` | version of the fact, starting at 1 |
| `occurred_at` | when the measurement or injection happened |
| `received_at` | when the producer actually received this information |
| `deleted` | the fact was deleted |

All timestamps are RFC 3339, **UTC**, always with milliseconds. No local UTC offset is provided.

**Unknown fields and values.** The producer adds fields and enum values without bumping `version` (seen on the real phone on 2026-12-15: the meal object `carb_evidence` and `carbs_source: "portion-scaled"`). Consumers ignore fields they do not know and never fail a page on them; `ddiary` stores an unknown `carbs_source` as not recorded and keeps the grams.

`occurred_at` and `received_at` are different things and never substitute for each other; the gap between them marks retroactive data.

> **Do not rely on `received_at >= occurred_at`.** For `source: "libre_ble"` points the measurement time is rounded to the nearest minute, so `occurred_at` may be **ahead** of `received_at` — in practice by seconds, by design by at most 30 s. A "received not before measured" check needs a one-minute tolerance.

---

## 3. `glucose`

```json
{
  "seq": 1052,
  "id": "glucose:1785089820000",
  "revision": 1,
  "type": "glucose",
  "occurred_at": "2026-07-26T18:17:00.000Z",
  "received_at": "2026-07-29T13:05:33.352Z",
  "deleted": false,
  "value": 7.232911080860354,
  "unit": "mmol/L",
  "source": "libre_ble"
}
```

| field | meaning |
|---|---|
| `value` | value as computed by the producer, **without extra rounding** |
| `unit` | currently always `mmol/L`; the format allows `mg/dL` too — read the field, do not assume |
| `source` | which channel produced the point |

This is the calibrated five-minute series the producer shows on its chart; historical and current values share one format.

**No `LO`/`HI` markers.** Out-of-range sensor values arrive as plain numbers (seen on the real phone: below 0 and above 100 mmol/L). On import, zero, negative, and non-finite values are skipped and counted in the sync result (never stored); positive values outside the plausible range are stored as `IMPLAUSIBLE` and hidden ([spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [D142](../journal.md)), so `LO`/`HI` never come from this source.

**Do not ignore `source`.** Values: `libre_ble`, `xdrip_sgv`, `xdrip_broadcast`, `libre_nfc`, `xdrip_import`. On some days two channels ran simultaneously with a constant offset between them; if they are not distinguished, a channel switch reads as a step change in the patient. On the real phone about 2% of readings have a reading of another channel within 60 s; `ddiary` stores every reading and its chart connects only readings of the same channel ([UI spec 0006](ui/0006-glucose-chart.md)).

---

## 4. `insulin`

```json
{
  "seq": 1053,
  "id": "insulin:event:1784930040000",
  "revision": 1,
  "type": "insulin",
  "occurred_at": "2026-07-24T22:34:00.000Z",
  "received_at": "2026-07-29T13:05:32.980Z",
  "deleted": false,
  "units": 4.5,
  "kind": "bolus",
  "product": "<rapid-acting product name>",
  "delivery_status": "delivered"
}
```

| field | values |
|---|---|
| `units` | units; an integer prints without a fractional part (`5`, not `5.0`) — parse as a number |
| `kind` | `bolus` · `basal` · `prime` |
| `product` | product name string (one rapid-acting, one long-acting) |
| `delivery_status` | always `delivered` |

- `bolus` — rapid-acting insulin for a meal or correction.
- `basal` — long-acting, one injection per day. Not a rate or profile: no pump, a single injection.
- `prime` — a priming shot "into the air" for a new cartridge. Insulin left the pen but **did not enter the body**. Exported flagged so consumers can exclude it; must not be included in calculations.

`delivery_status` is always `delivered` because the producer has no planned doses: only already-injected doses are recorded.

`product` is what is loaded in the pen, not a property of the individual dose: dose sources (NFC pen, xDrip, manual entry) do not transmit the product name.

---

## 5. `meal`

A meal the patient recorded themselves.

```json
{
  "seq": 1055,
  "id": "meal:207",
  "revision": 1,
  "type": "meal",
  "occurred_at": "2026-07-25T20:33:21.293Z",
  "received_at": "2026-07-29T13:05:33.012Z",
  "deleted": false,
  "text": "beet soup",
  "carbs_g": 41,
  "carbs_source": "manual",
  "analysis": "Beet soup\nNAME: Beet soup\n<description>\nMETA: Beet [conf 0.60 · med]; Kefir [conf 0.60 · med]\nGI: 45\nCARBS: 12–18 g\nCOMPOSITION: Beet = 7 carbs · 80 portion\nCOMPOSITION: Kefir = 6 carbs · 250 portion"
}
```

| field | meaning |
|---|---|
| `text` | what the patient wrote, verbatim |
| `carbs_g` | carbohydrates in grams, as recorded |
| `carbs_source` | where the grams came from |
| `protein_g` | protein in grams for the whole meal, as recorded *(planned additive field, [D147](../journal.md))* |
| `fat_g` | fat in grams for the whole meal, as recorded *(planned additive field, D147)* |
| `analysis` | LLM free-text analysis of the dish |

`occurred_at` is the time of the meal itself (set manually by the patient and editable retroactively), not when the record was made.

**`carbs_g`, `protein_g`, `fat_g`, `carbs_source`, and `analysis` may be absent.** They are then simply missing from the object — `null` is never sent. An absent analysis and an empty analysis are different things. The producer sends no `kcal`: a consumer computes it from the grams. `protein_g` and `fat_g` are planned: the producer already knows them (whole-meal totals in its analysis text) and adds them without a version bump; until then they are absent, and the analysis text is never parsed for them.

### `carbs_source`

Grams are almost always **a recorded estimate, not a weighing**:

| value | meaning |
|---|---|
| `manual` | entered by hand in the editor |
| `preset` | saved constant for this dish |
| `llm` | model estimate |
| `anchor` | derived from an external measurement — package label, weighed portion |
| absent | not recorded |

**Only `anchor` grams are real measurements.** The rest are estimates; averaging them with `anchor` in one series yields a coefficient that describes neither.

### `analysis` is free text, not JSON

Line-based with prefixes (in the producer it is written in the owner's language; prefixes here are translated for illustration). Newlines arrive as `\n` inside the JSON string. It may be parsed line by line, but **the format is not a contract**: it changes with the producer's prompt and any line may be missing.

### Not in `meal`

- photos (they stay in the producer's private storage);
- the bolus linked to the meal (the producer does not publish the meal ↔ injection link; match by time if needed);
- non-meal notes (context, tags such as "walk").

---

## 6. Corrections and deletions

A corrected fact keeps its `id`, increments `revision`, and arrives as a new journal record with a new `seq`. Apply by `id`; the higher `revision` wins.

```json
{"seq":1060,"id":"insulin:event:1784930040000","revision":2,"type":"insulin",
 "occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-25T09:12:04.220Z",
 "deleted":false,"units":5.0,"kind":"bolus","product":"<rapid-acting product name>","delivery_status":"delivered"}
```

Deletion:

```json
{"seq":1061,"id":"insulin:event:1784930040000","revision":3,"type":"insulin",
 "occurred_at":"2026-07-24T22:34:00.000Z","received_at":"2026-07-25T09:15:41.008Z",
 "deleted":true}
```

A `deleted: true` record has no medical fields — only identification and timestamps, enough to find and remove the record.

Re-polling **does not reissue** unchanged facts.

---

## 7. Data depth

History is served only from a fixed floor date (local midnight of the producer's phone; in UTC the first event may show the previous evening). Earlier data is not served. Meal records start at the same floor.

Depth may be limited over time. If the requested part of the journal is no longer stored, the producer returns `410` — restart from `after=0`. The API never silently skips removed records.

---

## 8. Errors

| code | when |
|---|---|
| `200` | normal response |
| `400` | `after` not an integer or negative; `limit` not an integer or outside 1…1000 |
| `410` | the requested part of the journal is no longer stored — restart from `after=0` |
| `500` | internal error |
| `503` | source temporarily unavailable — retry later |

Error body:

```json
{"error": "bad_request", "message": "limit must be between 1 and 1000"}
```

Error bodies never contain medical values. **An error never returns `glucose: 0`** — never interpret missing data as a measured zero.

---

## 9. Not returned

- raw sensor signal;
- fingerstick meter readings (a different device; not mixed into the sensor series);
- activity, sleep, steps, heart rate;
- meal photos;
- forecasts or any model output, including COB, IOB, and the meal ↔ injection link;
- **any dose recommendation** — only observations are exported.

The endpoint is read-only; writing through it is impossible.

---

## 10. Manual check

From the phone:

```bash
adb shell curl -s "http://127.0.0.1:29863/api/v1/events?after=0&limit=3"
```

From a laptop via port forwarding:

```bash
adb forward tcp:29863 tcp:29863
curl -s "http://127.0.0.1:29863/api/v1/events?after=0&limit=3"
```
