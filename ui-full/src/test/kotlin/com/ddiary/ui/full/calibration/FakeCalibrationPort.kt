package com.ddiary.ui.full.calibration

import java.time.LocalTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeCalibrationPort(initial: CalibrationModel = CalibrationModel()) : CalibrationPort {
    private val state = MutableStateFlow(initial)
    override val model = state

    var gate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null
    val exclusions = mutableListOf<Pair<String, Boolean>>()
    val enabledCalls = mutableListOf<Boolean>()

    fun emit(model: CalibrationModel) {
        state.value = model
    }

    override suspend fun setExcluded(recordId: String, excluded: Boolean) {
        exclusions += recordId to excluded
        gate?.await()
        failure?.let { throw it }
    }

    override suspend fun setEnabled(enabled: Boolean) {
        enabledCalls += enabled
        gate?.await()
        failure?.let { throw it }
    }
}

internal fun row(
    recordId: String = "r1",
    time: LocalTime = LocalTime.of(14, 5),
    kind: CheckKind = CheckKind.USED,
    excluded: Boolean = false,
) = FingerstickRow(
    recordId = recordId,
    time = time,
    meterMgDl = 124.0,
    factoryMgDl = 146.0,
    kind = kind,
    offsetMgDl = if (kind == CheckKind.USED) -22.0 else null,
    excluded = excluded,
)

internal fun withCorrection(
    offset: Double = -22.0,
    from: LocalTime = LocalTime.of(14, 5),
    factoryNow: Double? = 182.0,
    rows: List<FingerstickRow> = listOf(row()),
    enabled: Boolean = true,
) = CalibrationModel(
    enabled = enabled,
    correction = CorrectionNow(offset, from, factoryNow),
    fingersticks = rows,
)
