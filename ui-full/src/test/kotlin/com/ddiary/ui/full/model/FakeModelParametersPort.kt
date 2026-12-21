package com.ddiary.ui.full.model

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

internal val sampleTiming = TimingRow(
    insulinId = "fiasp",
    name = "Fiasp",
    peakMinutes = 55.0,
    durationMinutes = 300.0,
    defaultPeakMinutes = 55.0,
    defaultDurationMinutes = 300.0,
    origin = ModelOrigin.DEFAULT,
)

internal val sampleModel = ModelParametersModel(
    bodyWeightKg = 80.0,
    isf = ResolvedValue(39.6, ModelOrigin.DEFAULT),
    isfDefaultMgDl = 39.6,
    carbFactor = ResolvedValue(3.425, ModelOrigin.DEFAULT),
    carbFactorDefaultMgDl = 3.425,
    timings = listOf(sampleTiming),
)

internal class FakeModelParametersPort(initial: ModelParametersModel = sampleModel) : ModelParametersPort {
    private val state = MutableStateFlow(initial)
    var loadFailure: Throwable? = null
    var gate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null
    val calls = mutableListOf<String>()

    override val model: Flow<ModelParametersModel> = flow {
        loadFailure?.let { throw it }
        state.collect { emit(it) }
    }

    fun emit(model: ModelParametersModel) {
        state.value = model
    }

    private suspend fun record(call: String) {
        calls += call
        gate?.await()
        failure?.let { throw it }
    }

    override suspend fun setBodyWeight(kg: Double?) = record("weight $kg")

    override suspend fun setManualIsf(mgDlPerU: Double?) = record("isf $mgDlPerU")

    override suspend fun setManualCarbFactor(mgDlPerG: Double?) = record("carb $mgDlPerG")

    override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) =
        record("timing $insulinId $peakMinutes $durationMinutes")

    override suspend fun clearManualTiming(insulinId: String) = record("clear $insulinId")
}
