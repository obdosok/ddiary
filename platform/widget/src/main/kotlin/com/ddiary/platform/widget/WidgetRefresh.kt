package com.ddiary.platform.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Redraws every placed widget. A failure is logged once with a trace id and without any reading
 * (ADR 0008); the widget keeps its last content.
 */
suspend fun refreshWidget(context: Context, dependencies: WidgetDependencies) {
    try {
        DdiaryWidget().updateAll(context)
    } catch (error: IllegalStateException) {
        logWidgetFailure(dependencies, error)
    } catch (error: IOException) {
        logWidgetFailure(dependencies, error)
    }
}

/** Refreshes the widget on every change of the latest reading, until [scope] is cancelled. */
fun startWidgetRefreshOnLatestReading(context: Context, dependencies: WidgetDependencies, scope: CoroutineScope) {
    val appContext = context.applicationContext
    scope.launch {
        dependencies.glucoseRepository.observeLatestReading()
            .map { it?.id to it?.updatedAtMs }
            .distinctUntilChanged()
            .collect { refreshWidget(appContext, dependencies) }
    }
}

internal fun logWidgetFailure(dependencies: WidgetDependencies, error: Throwable) {
    dependencies.logger.log(
        LogRecord(
            traceId = TraceId(dependencies.idGenerator.nextId()),
            utcEpochMs = dependencies.clock.nowUtcEpochMs(),
            severity = Severity.ERROR,
            eventCode = LogEventCode("widget.update_failed"),
            error = RedactedError.from(error),
        ),
    )
}
