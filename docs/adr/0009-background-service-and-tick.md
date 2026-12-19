# ADR 0009: Background Service and Sync Tick (`:platform:background`)

## Status

Proposed (2026-12-19)

## Based on research

none (the mechanism is the one the owner's companion app runs reliably on the owner's phone; the first implementation PR's overnight phone check confirms it before this ADR is accepted)

## Context

- The product needs glucose data current in the background at the CGM cadence (about 5 minutes), for the widget, the ongoing notification, a later watch server, and later alerts ([journal D137](../journal.md), [T11.29](../tasks/C11/T11.29-continuous-background-sync.md)). Today both apps sync only on app open and by Refresh ([D136](../journal.md)).
- WorkManager's minimum period is 15 minutes, too slow. Under Doze a foreground service alone does not keep the CPU awake: `Handler` and coroutine `delay` timers stop in deep sleep; only an `RTC_WAKEUP` alarm set with `setExactAndAllowWhileIdle` fires on time (inexact allow-while-idle alarms are throttled to about one per 9 minutes).
- With target SDK 36 every foreground service declares a type. `dataSync` is capped at 6 hours a day from Android 15 and may not start from `BOOT_COMPLETED`; `connectedDevice` needs a connected-device runtime permission and fits only BLE work; `specialUse` has no time cap and may start at boot.
- `full` will later stream a Libre 2 sensor over BLE (`:cgm-direct`, Level F) and needs a long-running connection inside the same process; the owner wants one foreground service and one notification per app, not two (coordination of the parallel epics, 2026-12-19).
- `:app-store` and `:app-full` are separate composition roots that may not share `full`-only code ([ADR 0002](0002-store-and-full-editions.md)); both would otherwise duplicate the same service, alarm, boot and notification code.

## Decision

### 1. One Level A module `:platform:background` (Android, `C11`)

- Depends on `:core:common` only (plus AndroidX core). It knows nothing about sources, glucose or editions: it runs work the app registers.
- Holds the foreground service (`BackgroundService`), the tick scheduler, the boot receiver, a bounded wake lock, and the notification channel and builder.
- Port for the work: `BackgroundJob` — `onTick()` (a suspend call made on every tick while holding the wake lock), the foreground-service types the job needs, and the longest tick interval it accepts. The app registers its jobs once, in its composition root.
- **Long-lived jobs:** a job may also implement `onStart(scope)`: it starts with the service, runs in a scope the service cancels when it stops, and keeps its own short checks (for example a BLE link check every ~20 s) inside that scope; such a job can ask for a shorter tick (at least 1 minute) as its Doze-proof recovery, since its own timers stop in deep sleep.
- **Job wake locks:** a job may take its own partial wake lock for a bounded step such as BLE connection setup, at most 60 seconds, through a helper of this module that applies the same timeout and release rules as the tick's lock.
- Port for the notification text: `OngoingNotificationContent` — a `Flow` of title and text that the app supplies; the module only renders it.

### 2. Foreground service type `specialUse`

- Each app declares the service in its own manifest with `foregroundServiceType="specialUse"` and the `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` reason "Continuous CGM data display from a local source"; `exported="false"`.
- **Level F hook:** in `full` the service declaration is `specialUse|connectedDevice` once `:cgm-direct` lands; `:app-full` registers the BLE work as a long-lived `BackgroundJob` that needs `connectedDevice`. The service calls `startForeground` with `specialUse` plus `connectedDevice` only while `BLUETOOTH_CONNECT` is granted (re-calling it when the grant arrives); without the grant it runs with `specialUse` alone and the BLE job does not start. `:app-store` never declares `connectedDevice`. No second service.

### 3. Tick under Doze

- An `RTC_WAKEUP` alarm through `setExactAndAllowWhileIdle`, re-armed on every fire (one-shot), to an explicit, non-exported receiver with an immutable `PendingIntent`.
- Cadence (owner, as in the companion app: data on the wrist and the widget within about a minute of the sensor grid): the companion's events API serves the calibrated 5-minute grid only, so the next tick is 5 minutes 30 seconds after the newest reading; a tick that finds nothing new retries every minute up to 4 times, then falls back to a plain 5-minute tick until data returns. The cadence comes from the app's job (the longest interval each job accepts), not from this module.
- Exact-alarm permission: `:app-full` declares `USE_EXACT_ALARM` (sideloaded, granted at install); `:app-store` declares `SCHEDULE_EXACT_ALARM`, asks for it from Settings, and without it falls back to `setAndAllowWhileIdle` (the background still works, slower in deep sleep).
- A tick takes a partial wake lock with a 60-second timeout, runs every job's `onTick()` in order, and releases the lock; a job failure is logged once with a `trace_id` ([ADR 0008](0008-error-logging-foundation.md)) and does not stop the other jobs or the next tick.

### 4. Start, stop, boot and battery

- The service starts when the app opens and the user's "Background updates" setting is on, and from `BOOT_COMPLETED` (`RECEIVE_BOOT_COMPLETED`, receiver `exported="false"`); `START_STICKY` lets the system restart it.
- Turning the setting off stops the service and cancels the alarm.
- Settings explain and open, never force: the notification permission (Android 13+), the exact-alarm permission (`store`), and the battery-optimisation exemption through `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission); a note covers vendor autostart settings ([spec 8.2](../spec.md#82-local-server-for-smartwatches-xiaomi-amazfit--zepp-os-mixed-levels-a-b-f)).

### 5. Ongoing notification

- One silent channel (no sound, no vibration, no badge) at default importance, so vendor launchers keep it on the lock screen; updated only when its content changes (`setOnlyAlertOnce`).
- Level A content in both apps: the latest reading in the global unit, its time, and the source trend only when the source gave one; the stale and no-data states use the reading header's rules ([UI spec 0006](../specs/ui/0006-glucose-chart.md)). Level B additions in `full` come only from `:app-full`'s content flow.
- Tapping opens the app on Home.

### 6. Consumers read the existing flows

- The widget, the notification and the later watch server read `:diary`'s existing reactive reads (`observeLatestReading`, `observeReadingsBetween`) on the `glucose_reading (timestamp_utc_ms, id)` index; the widget is refreshed by a `BackgroundJob` after each tick and when the latest reading changes. The typed change stream ([T03.5](../tasks/C03/T03.5-reactive-db-change-stream.md)) is not needed here and waits for the alerts epic.

## Consequences

- One service, one notification and one tick per app; the Libre 2 BLE work later joins the same service without a new mechanism.
- Exact alarms every 5 minutes cost a little battery (one loopback request per tick); the wake lock is bounded.
- `store` on Google Play would need the `specialUse` justification and the user's exact-alarm grant; without the grant it degrades to inexact ticks.
- If the overnight phone check shows gaps longer than 10 minutes, this ADR is revised before the widget work builds on it.
