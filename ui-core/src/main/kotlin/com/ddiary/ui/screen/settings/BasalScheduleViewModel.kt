package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SaveBasalScheduleUseCase
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.composer.InsulinValidationError
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.InsulinDoseParseResult
import java.time.LocalTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MINUTES_PER_HOUR = 60

/** State holder of the basal schedule screen: form, live validation, pickers, Save and discard (UI spec 0005). */
class BasalScheduleViewModel(
    observeBasalSchedule: ObserveBasalScheduleUseCase,
    private val saveBasalSchedule: SaveBasalScheduleUseCase,
    observeInsulinCatalog: ObserveInsulinCatalogUseCase,
    private val resolveDefaultInsulin: ResolveDefaultInsulinUseCase,
    private val formatter: InsulinDoseFormatter,
    private val idGenerator: IdGenerator,
) : ViewModel() {
    private val mutableState = MutableStateFlow(BasalScheduleUiState())
    private val effectChannel = Channel<BasalScheduleUiEffect>(Channel.BUFFERED)
    private var opening = BasalScheduleUiState()
    private var catalogEntries: List<InsulinCatalogEntry> = emptyList()

    val state: StateFlow<BasalScheduleUiState> = mutableState.asStateFlow()
    val effects: Flow<BasalScheduleUiEffect> = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            val schedule = observeBasalSchedule().first()
            val insulinId = schedule?.insulinId ?: resolveDefaultInsulin(InsulinCategory.BASAL)
            val loaded = scheduleState(schedule, insulinId, formatter).copy(isLoaded = true)
            opening = loaded
            mutableState.update {
                loaded.copy(basalInsulins = pickableBasal(catalogEntries, insulinId))
            }
        }
        viewModelScope.launch {
            observeInsulinCatalog().collect { entries ->
                catalogEntries = entries
                mutableState.update { current ->
                    current.copy(basalInsulins = pickableBasal(entries, current.insulinId)).validated(formatter)
                }
            }
        }
    }

    fun onFrequencySelected(frequency: BasalFrequency) {
        if (!state.value.isLoaded) return
        mutableState.update {
            it.copy(frequency = frequency, timePickerDose = null, insulinPickerVisible = false, saveError = false)
                .validated(formatter)
        }
    }

    fun onDoseTimeClicked(dose: Int) {
        if (!state.value.isLoaded) return
        mutableState.update { it.copy(timePickerDose = dose, insulinPickerVisible = false) }
    }

    fun onDoseTimeSelected(time: LocalTime) {
        if (!state.value.isLoaded) return
        val dose = state.value.timePickerDose ?: return
        mutableState.update { current ->
            val next = if (dose == 1) current.copy(firstTime = time) else current.copy(secondTime = time)
            next.copy(timePickerDose = null, saveError = false).validated(formatter)
        }
    }

    fun onPickerDismissed() = mutableState.update {
        it.copy(timePickerDose = null, insulinPickerVisible = false)
    }

    fun onDoseTextChanged(dose: Int, text: String) {
        if (!state.value.isLoaded) return
        mutableState.update { current ->
            val next = if (dose == 1) current.copy(firstDoseText = text) else current.copy(secondDoseText = text)
            next.copy(saveError = false).validated(formatter)
        }
    }

    fun onInsulinClicked() {
        if (!state.value.isLoaded) return
        mutableState.update { it.copy(insulinPickerVisible = true, timePickerDose = null) }
    }

    fun onInsulinSelected(insulinId: String) {
        if (!state.value.isLoaded) return
        if (state.value.basalInsulins.none { it.id == insulinId }) return
        mutableState.update {
            it.copy(
                insulinId = insulinId,
                basalInsulins = pickableBasal(catalogEntries, insulinId),
                insulinPickerVisible = false,
                saveError = false,
            ).validated(formatter)
        }
    }

    fun onSaveClicked() {
        val snapshot = state.value.validated(formatter)
        if (!snapshot.isLoaded || snapshot.isSaving || !snapshot.isValid) return
        val schedule = buildSchedule(snapshot, formatter)
        val traceId = TraceId(idGenerator.nextId())
        mutableState.update { it.copy(isSaving = true, saveError = false).validated(formatter) }
        viewModelScope.launch {
            val failure = runCatching { saveBasalSchedule(schedule, traceId) }.exceptionOrNull()
            if (failure is CancellationException || failure is Error) throw failure
            if (failure != null) {
                mutableState.update { it.copy(isSaving = false, saveError = true) }
            } else {
                opening = snapshot.copy(
                    isSaving = false,
                    saveError = false,
                    timePickerDose = null,
                    insulinPickerVisible = false,
                    discardDialogVisible = false,
                )
                mutableState.value = opening
                effectChannel.send(BasalScheduleUiEffect.NavigateBack)
            }
        }
    }

    /** Returns true when leaving is blocked by the discard dialog; false when the caller may leave. */
    fun onBackRequested(): Boolean {
        val current = state.value
        if (!current.isLoaded) return false
        val dirty = !current.isSaving && isDirty(current, opening)
        if (dirty) {
            mutableState.update {
                it.copy(discardDialogVisible = true, timePickerDose = null, insulinPickerVisible = false)
            }
        }
        return current.isSaving || dirty
    }

    fun onDiscardDecision(keepEditing: Boolean) {
        if (keepEditing) {
            mutableState.update { it.copy(discardDialogVisible = false) }
        } else {
            mutableState.update {
                opening.copy(basalInsulins = pickableBasal(catalogEntries, opening.insulinId))
            }
            effectChannel.trySend(BasalScheduleUiEffect.NavigateBack)
        }
    }
}

private fun pickableBasal(entries: List<InsulinCatalogEntry>, insulinId: String?): List<InsulinCatalogEntry> =
    entries.filter { it.category == InsulinCategory.BASAL && (!it.isHidden || it.id == insulinId) }

private fun isDirty(state: BasalScheduleUiState, opening: BasalScheduleUiState): Boolean =
    state.copy(basalInsulins = emptyList()) != opening.copy(basalInsulins = emptyList())

private fun scheduleState(
    schedule: BasalSchedule?,
    insulinId: String?,
    formatter: InsulinDoseFormatter,
): BasalScheduleUiState {
    val doses = schedule?.doses.orEmpty()
    return BasalScheduleUiState(
        frequency = when (doses.size) {
            0 -> BasalFrequency.OFF
            1 -> BasalFrequency.ONCE
            else -> BasalFrequency.TWICE
        },
        firstTime = doses.getOrNull(0)?.localMinuteOfDay?.toLocalTime(),
        secondTime = doses.getOrNull(1)?.localMinuteOfDay?.toLocalTime(),
        firstDoseText = doses.getOrNull(0)?.let { formatter.formatDose(it.standardDose) }.orEmpty(),
        secondDoseText = doses.getOrNull(1)?.let { formatter.formatDose(it.standardDose) }.orEmpty(),
        insulinId = insulinId,
    ).validated(formatter)
}

private fun buildSchedule(state: BasalScheduleUiState, formatter: InsulinDoseFormatter): BasalSchedule? {
    if (state.frequency == BasalFrequency.OFF) return null
    val times = listOfNotNull(state.firstTime, state.secondTime.takeIf { state.frequency == BasalFrequency.TWICE })
    val doses = listOf(state.firstDoseText, state.secondDoseText)
    return BasalSchedule(
        insulinId = requireNotNull(state.insulinId),
        doses = times.mapIndexed { index, time ->
            ScheduledBasalDose(time.toMinuteOfDay(), units(doses[index], formatter))
        },
    )
}

private fun units(text: String, formatter: InsulinDoseFormatter): InsulinUnits =
    requireNotNull(formatter.parse(text) as? InsulinDoseParseResult.Valid).units

private fun BasalScheduleUiState.validated(formatter: InsulinDoseFormatter): BasalScheduleUiState {
    if (frequency == BasalFrequency.OFF) {
        return copy(firstDoseError = null, secondDoseError = null, timesTooClose = false, isValid = true)
    }
    val firstError = doseError(firstDoseText, formatter)
    val secondError = if (frequency == BasalFrequency.TWICE) doseError(secondDoseText, formatter) else null
    val tooClose = frequency == BasalFrequency.TWICE &&
        firstTime != null && secondTime != null &&
        !BasalSchedule.dosesFarEnoughApart(firstTime.toMinuteOfDay(), secondTime.toMinuteOfDay())
    val timesPresent = firstTime != null && (frequency == BasalFrequency.ONCE || secondTime != null)
    val dosesValid = firstError == null && (frequency == BasalFrequency.ONCE || secondError == null)
    return copy(
        firstDoseError = firstError,
        secondDoseError = secondError,
        timesTooClose = tooClose,
        isValid = timesPresent && !tooClose && dosesValid && insulinId != null,
    )
}

private fun doseError(text: String, formatter: InsulinDoseFormatter): InsulinValidationError? =
    when (formatter.parse(text)) {
        InsulinDoseParseResult.Empty -> InsulinValidationError.REQUIRED
        InsulinDoseParseResult.NotANumber -> InsulinValidationError.NOT_A_NUMBER
        InsulinDoseParseResult.NotPositive -> InsulinValidationError.NOT_POSITIVE
        is InsulinDoseParseResult.Valid -> null
    }

private fun LocalTime.toMinuteOfDay(): Int = hour * MINUTES_PER_HOUR + minute

private fun Int.toLocalTime(): LocalTime = LocalTime.of(this / MINUTES_PER_HOUR, this % MINUTES_PER_HOUR)
