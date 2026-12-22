package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.LogEventCode
import com.ddiary.diary.MealEntryInput
import com.ddiary.diary.MealReading
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.forecast.DextroseReading
import com.ddiary.forecast.ForecastPoint
import com.ddiary.forecast.isDextroseRowVisible
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The glucose facts the visibility rule reads; [falling] is the current direction of the app-computed trend. */
internal class DextroseInputs(
    val reading: DextroseReading?,
    val falling: Boolean,
    val forecast: List<ForecastPoint>,
)

/** The ports of the row; [saveWeight] stores the tablet weight, [ticks] re-evaluate the row as time passes. */
internal class DextroseSources(
    val inputs: Flow<DextroseInputs>,
    val weight: Flow<Double?>,
    val saveWeight: suspend (Double) -> Unit,
    val ticks: Flow<Unit>,
    val started: SharingStarted = SharingStarted.Eagerly,
)

/**
 * Owner of the dextrose count (UI spec 0014 Dextrose row, D447). Every tap, undo and weight save goes through one
 * queue and one consumer, so N fast taps make one record of N tablets and none is lost while a write is in flight.
 * Before each edit the stored record is read: if its `updatedAtMs` is no longer the one of our last write, the user
 * edited it or deleted it, so it is left alone and the next tablet starts a new record. The count lives in memory only,
 * so after a process restart a tap starts a new record. It logs and never advises.
 */
internal class DextroseRowController(
    scope: CoroutineScope,
    private val sources: DextroseSources,
    private val meals: DextroseMeals,
    private val clock: Clock,
    private val failures: AlertFailureLog,
    private val mealName: String,
) {
    private sealed interface Command {
        data object Tap : Command

        data object Undo : Command

        data class SaveWeight(val grams: Double, val thenAdd: Boolean) : Command
    }

    private class Session(val written: MealReading, val count: Int, val grams: Double, val lastTapMs: Long)

    private val commands = Channel<Command>(Channel.UNLIMITED)
    private val session = MutableStateFlow<Session?>(null)
    private val weightDialog = MutableStateFlow(false)
    private val storageError = MutableStateFlow(false)

    val state: StateFlow<DextroseRowState> = combine(
        sources.inputs,
        sources.weight,
        session,
        combine(weightDialog, storageError) { dialog, error -> dialog to error },
        sources.ticks,
    ) { inputs, weight, current, flags, _ ->
        val now = clock.nowUtcEpochMs()
        val counting = current?.takeIf { now - it.lastTapMs <= SESSION_WINDOW_MS }
        DextroseRowState(
            visible = counting != null ||
                isDextroseRowVisible(inputs.reading, inputs.falling, inputs.forecast, now),
            tabletGrams = counting?.grams ?: weight,
            count = counting?.count ?: 0,
            lastTapMs = counting?.lastTapMs ?: 0L,
            weightDialog = flags.first,
            storageError = flags.second,
        )
    }.stateIn(scope, sources.started, DextroseRowState())

    init {
        scope.launch {
            for (command in commands) {
                val failure = runCatching { handle(command) }.exceptionOrNull()
                if (failure is CancellationException || failure is Error) throw failure
                if (failure != null) fail(failure)
            }
        }
    }

    fun onAddClick() {
        commands.trySend(Command.Tap)
    }

    fun onUndoClick() {
        commands.trySend(Command.Undo)
    }

    /**
     * Saves the typed weight. From the dialog the first tap opened, that tap then logs one tablet ([logTablet]);
     * from Settings nothing is logged. A failure is logged once and shown on the row.
     */
    fun onWeightSaved(grams: Double, logTablet: Boolean = true) {
        commands.trySend(Command.SaveWeight(grams, logTablet))
    }

    fun onWeightDismissed() {
        weightDialog.value = false
    }

    private suspend fun handle(command: Command) {
        when (command) {
            Command.Tap -> {
                val grams = sources.weight.first()
                if (grams == null) weightDialog.value = true else addTablet(grams)
            }
            Command.Undo -> removeTablet()
            is Command.SaveWeight -> if (command.grams.isFinite() && command.grams in MIN_GRAMS..MAX_GRAMS) {
                sources.saveWeight(command.grams)
                weightDialog.value = false
                if (command.thenAdd) addTablet(command.grams)
            }
        }
    }

    private suspend fun addTablet(grams: Double) {
        storageError.value = false
        val now = clock.nowUtcEpochMs()
        val prior = unchangedSession(now)?.takeIf { it.grams == grams }
        val count = (prior?.count ?: 0) + 1
        val time = prior?.written?.eventTime ?: EventTime(now, clock.currentUtcOffsetSeconds())
        val input = dextroseMealInput(mealName, count, grams, time)
        val written = if (prior == null) meals.log(input) else editOrStartNew(prior, input, now, grams)
        session.value = Session(written, written.meal.components.single().unitCount.toInt(), grams, now)
    }

    // A record deleted between the guard read and the edit starts a new one with this tablet alone.
    private suspend fun editOrStartNew(prior: Session, input: MealEntryInput, now: Long, grams: Double): MealReading =
        try {
            meals.edit(prior.written.id, input)
        } catch (_: DomainError.NotFound) {
            meals.log(dextroseMealInput(mealName, 1, grams, EventTime(now, clock.currentUtcOffsetSeconds())))
        }

    private suspend fun removeTablet() {
        storageError.value = false
        val now = clock.nowUtcEpochMs()
        val current = unchangedSession(now) ?: return
        if (current.count == 1) {
            meals.delete(current.written.id)
            session.value = null
        } else {
            val count = current.count - 1
            val input = dextroseMealInput(mealName, count, current.grams, current.written.eventTime)
            val written = meals.edit(current.written.id, input)
            session.value = Session(written, count, current.grams, current.lastTapMs)
        }
    }

    // The session only while it is inside its window and the stored record is still the one we wrote last.
    private suspend fun unchangedSession(now: Long): Session? {
        val current = session.value
        val stored = current?.takeIf { now - it.lastTapMs <= SESSION_WINDOW_MS }?.let { meals.find(it.written.id) }
        val unchanged = current?.takeIf { stored != null && stored.updatedAtMs == it.written.updatedAtMs }
        if (unchanged == null) session.value = null
        return unchanged
    }

    // The meal services log their own storage failures once; anything else is logged here, always without values.
    private fun fail(failure: Throwable) {
        if (failure !is DomainError.Storage) failures.error(WRITE_FAILED, failure)
        storageError.value = true
    }

    private companion object {
        val WRITE_FAILED = LogEventCode("dextrose.write_failed")
        const val SESSION_WINDOW_MS = 10 * 60_000L
        const val MIN_GRAMS = 0.5
        const val MAX_GRAMS = 20.0
    }
}
