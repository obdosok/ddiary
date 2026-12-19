package com.ddiary.calibration

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The lens the pipeline holds: it delegates to the one the coordinator last [set], bound to that lens's
 * sensor serial, and shows the factory value for any other serial, so a new sensor inherits nothing even
 * before the coordinator has seen it (spec 0010 item 1). A failing lens must not stop the pipeline, so
 * the factory value is shown and the failure is logged once, without values.
 */
internal class GuardedLens(
    initial: CalibrationLens,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) : CalibrationLens {
    private class Bound(val serial: String?, val lens: CalibrationLens)

    private val current = MutableStateFlow(Bound(null, initial))
    private var failureLogged = false

    /** Binds [lens] to [serial]; a null serial binds nothing, so every sensor shows its factory value. */
    fun set(serial: String?, lens: CalibrationLens) {
        current.value = Bound(serial, lens)
    }

    override fun apply(factoryMgDl: Double, time: EventTime, serial: String): Double {
        val bound = current.value
        return if (bound.serial != serial) factoryMgDl else applyGuarded(bound.lens, factoryMgDl, time, serial)
    }

    private fun applyGuarded(lens: CalibrationLens, factoryMgDl: Double, time: EventTime, serial: String): Double =
        runCatching { lens.apply(factoryMgDl, time, serial) }
            .onFailure(::logOnce)
            .getOrDefault(factoryMgDl)

    private fun logOnce(failure: Throwable) {
        if (failureLogged) return
        failureLogged = true
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = LENS_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }

    private companion object {
        val LENS_FAILED = LogEventCode("calibration.lens_failed")
    }
}
