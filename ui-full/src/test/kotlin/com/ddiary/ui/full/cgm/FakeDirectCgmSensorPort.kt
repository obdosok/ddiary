package com.ddiary.ui.full.cgm

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeDirectCgmSensorPort(initial: DirectCgmModel = DirectCgmModel()) : DirectCgmSensorPort {
    private val state = MutableStateFlow(initial)
    override val model = state

    var tagGate: CompletableDeferred<Unit>? = null
    var readGate: CompletableDeferred<Unit>? = null
    var scanOutcome: ScanOutcome = ScanOutcome.Done(0)
    var takeOverOutcome: ScanOutcome = ScanOutcome.Done(0)
    var scanFailure: Throwable? = null
    var scans = 0
    val takeOvers = mutableListOf<String>()
    var releases = 0
    var trusts = 0

    fun emit(model: DirectCgmModel) {
        state.value = model
    }

    override suspend fun scan(onTagRead: () -> Unit): ScanOutcome {
        scans += 1
        tagGate?.await()
        onTagRead()
        readGate?.await()
        scanFailure?.let { throw it }
        return scanOutcome
    }

    override suspend fun takeOver(serial: String): ScanOutcome {
        takeOvers += serial
        return takeOverOutcome
    }

    override suspend fun release() {
        releases += 1
    }

    override suspend fun trustNewOop2Signature() {
        trusts += 1
    }
}

internal fun card(
    pill: SensorPill = SensorPill.Streaming(1),
    serial: String = "SERIAL1",
) = SensorCardModel(
    serial = serial,
    pill = pill,
    runningMinutes = 3 * 1440 + 4 * 60,
    timeLeftMinutes = 10 * 1440 + 20 * 60,
)
