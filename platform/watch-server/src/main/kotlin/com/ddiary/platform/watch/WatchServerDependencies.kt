package com.ddiary.platform.watch

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger

/** Ports and adapters the server runs on, wired by the composition roots (docs/architecture.md 2.4). */
data class WatchServerDependencies(
    val readings: WatchReadings,
    val clock: Clock,
    val idGenerator: IdGenerator,
    val logger: Logger,
    /** Battery percent from the app adapter, -1 when unknown. */
    val batteryPercent: () -> Int = { -1 },
    /** Called on every request, so a `full` extension follows the current reading (T11.35). */
    val extension: suspend () -> WatchExtension = { WatchExtension.EMPTY },
    /** Level A last bolus and meal, served by both apps (D251); read on every request. */
    val treatment: suspend () -> WatchTreatment = { WatchTreatment.NONE },
)
