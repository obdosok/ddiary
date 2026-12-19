package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.ChangePenInsulinResult
import com.ddiary.diary.ChangePenInsulinUseCase
import com.ddiary.diary.ForgetPenUseCase
import com.ddiary.diary.ObserveAirShotWindowUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ObservePensUseCase
import com.ddiary.diary.SetAirShotWindowUseCase
import com.ddiary.domain.insulin.AirShotWindow
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SERIAL_TAIL = 4

/**
 * State holder of Settings → NFC pens and the air-shot window (UI spec 0009 section 2): lists the
 * remembered pens, changes a pen's insulin, forgets a pen after confirmation, and reads the NFC
 * adapter again whenever the screen resumes because the user toggles it outside the app.
 */
class NfcPensViewModel(private val dependencies: NfcPensDependencies) : ViewModel() {
    private val mutableState = MutableStateFlow(NfcPensUiState(nfc = dependencies.nfcSystem.read()))

    val state: StateFlow<NfcPensUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                dependencies.observePens(),
                dependencies.observeInsulinCatalog(),
            ) { pens, catalog ->
                val names = catalog.associate { it.id to it.name }
                val rows = pens.map { pen ->
                    NfcPenRow(
                        serial = pen.serial,
                        model = pen.model,
                        insulinId = pen.insulinId,
                        insulinName = names[pen.insulinId] ?: pen.insulinId,
                        lastFour = pen.serial.takeLast(SERIAL_TAIL),
                        lastReadUtcMs = pen.lastReadUtcMs,
                    )
                }
                rows to catalog.filterNot { it.isHidden }
            }.collect { (rows, visible) ->
                mutableState.update {
                    it.copy(pens = rows, visibleInsulins = visible, nowMs = dependencies.clock.nowUtcEpochMs())
                }
            }
        }
        viewModelScope.launch {
            dependencies.observeAirShotWindow().collect { window ->
                mutableState.update { it.copy(airShotWindow = window) }
            }
        }
    }

    fun onResumed() {
        mutableState.update { it.copy(nfc = dependencies.nfcSystem.read(), nowMs = dependencies.clock.nowUtcEpochMs()) }
    }

    fun onPenClick(serial: String) = mutableState.showDialog(NfcPenDialog.Actions(serial))

    fun onDialogDismiss() = mutableState.showDialog(null)

    fun onChangeInsulinClick() {
        val serial = mutableState.value.dialog?.serial ?: return
        val pen = mutableState.value.pens.firstOrNull { it.serial == serial } ?: return
        val isVisible = mutableState.value.visibleInsulins.any { it.id == pen.insulinId }
        mutableState.showDialog(NfcPenDialog.ChangeInsulin(serial, if (isVisible) pen.insulinId else ""))
    }

    fun onInsulinChosen(insulinId: String) {
        mutableState.update { state ->
            val dialog = state.dialog as? NfcPenDialog.ChangeInsulin ?: return@update state
            state.copy(dialog = dialog.copy(chosenInsulinId = insulinId))
        }
    }

    fun onInsulinSave() {
        val dialog = mutableState.value.dialog as? NfcPenDialog.ChangeInsulin ?: return
        if (dialog.chosenInsulinId.isEmpty()) return
        val traceId = TraceId(dependencies.idGenerator.nextId())
        write {
            val result = dependencies.changePenInsulin(dialog.serial, dialog.chosenInsulinId, traceId)
            result == ChangePenInsulinResult.Changed
        }
    }

    fun onForgetClick() {
        val serial = mutableState.value.dialog?.serial ?: return
        mutableState.showDialog(NfcPenDialog.ForgetConfirm(serial))
    }

    fun onForgetConfirm() {
        val dialog = mutableState.value.dialog as? NfcPenDialog.ForgetConfirm ?: return
        val traceId = TraceId(dependencies.idGenerator.nextId())
        write {
            dependencies.forgetPen(dialog.serial, traceId)
            true
        }
    }

    fun onAirShotWindowSelected(window: AirShotWindow) {
        val traceId = TraceId(dependencies.idGenerator.nextId())
        write(closeDialog = false) {
            dependencies.setAirShotWindow(window, traceId)
            true
        }
    }

    private fun write(closeDialog: Boolean = true, action: suspend () -> Boolean) {
        viewModelScope.launch {
            val outcome = runCatching { action() }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            val saved = outcome.getOrDefault(false)
            mutableState.update {
                it.copy(saveError = !saved, dialog = if (closeDialog) null else it.dialog)
            }
        }
    }
}

private fun MutableStateFlow<NfcPensUiState>.showDialog(dialog: NfcPenDialog?) {
    update { it.copy(dialog = dialog) }
}

/** Builds the NFC pens state holder from plain dependencies. */
fun nfcPensViewModelFactory(dependencies: NfcPensDependencies): ViewModelProvider.Factory =
    viewModelFactory { initializer { NfcPensViewModel(dependencies) } }
