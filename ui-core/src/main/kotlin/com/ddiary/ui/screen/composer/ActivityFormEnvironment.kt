package com.ddiary.ui.screen.composer

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel

internal data class ActivityFormEnvironment(
    val ports: ComposerActivityPorts,
    val idGenerator: IdGenerator,
    val logger: Logger,
    val time: ManualGlucoseTime,
    val scope: CoroutineScope,
    val effectChannel: Channel<ComposerUiEffect>,
    val onSaved: (String, ActivitySession?) -> Unit,
    val onDeleted: (String) -> Unit,
    val editorHooks: ActivityEditorHooks,
)

/** The composer-level steps around opening the editor for a session, supplied by the view model. */
internal class ActivityEditorHooks(
    val onOpening: () -> Unit,
    val onLoaded: () -> Unit,
    val freshState: (EventTime) -> ComposerUiState,
)

/** Logs one failure, redacted, with no time, type or note (ADR 0008). */
internal fun ActivityFormEnvironment.logFailure(eventCode: LogEventCode, traceId: TraceId, failure: Throwable) {
    logManualGlucoseFailure(
        logger = logger,
        utcEpochMs = time.nowUtcEpochMs(),
        eventCode = eventCode,
        traceId = traceId,
        failure = failure,
    )
}
