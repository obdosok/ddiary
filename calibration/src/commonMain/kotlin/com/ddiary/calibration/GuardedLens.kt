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
 * The lens the pipeline holds: it delegates to the one the coordinator last [set], so the pipeline
 * never changes. A failing lens must not stop the pipeline, so the factory value is shown and the
 * failure is logged once, without values.
 */
internal class GuardedLens(
    initial: CalibrationLens,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
    private val logger: Logger,
) : CalibrationLens {
    private val current = MutableStateFlow(initial)
    private var failureLogged = false

    fun set(lens: CalibrationLens) {
        current.value = lens
    }

    override fun apply(factoryMgDl: Double, time: EventTime): Double =
        runCatching { current.value.apply(factoryMgDl, time) }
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
