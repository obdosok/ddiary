package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.MealEntryInput
import com.ddiary.diary.MealReading
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.meal.MealRecord
import com.ddiary.forecast.DextroseReading
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private class FakeDextroseMeals(private val clock: TestClock) : DextroseMeals {
    val stored = LinkedHashMap<String, MealReading>()
    var logGate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null
    var logCalls = 0
    var editCalls = 0

    override suspend fun log(input: MealEntryInput): MealReading {
        logCalls += 1
        logGate?.await()
        failure?.let { throw it }
        val reading = MealReading(
            id = "meal-${stored.size + 1}",
            meal = MealRecord(text = input.text, components = input.components, source = SourceId.MANUAL),
            eventTime = input.eventTime,
            externalId = null,
            updatedAtMs = clock.now,
        )
        stored[reading.id] = reading
        return reading
    }

    override suspend fun find(id: String): MealReading? = stored[id]

    override suspend fun edit(id: String, input: MealEntryInput): MealReading {
        editCalls += 1
        failure?.let { throw it }
        val existing = stored[id] ?: throw DomainError.NotFound()
        val updated = existing.copy(
            meal = existing.meal.copy(text = input.text, components = input.components),
            updatedAtMs = clock.now,
        )
        stored[id] = updated
        return updated
    }

    override suspend fun delete(id: String) {
        stored.remove(id)
    }

    fun tablets(id: String): Int = stored.getValue(id).meal.components.single().unitCount.toInt()
}

private class TestClock(var now: Long = START_MS) : Clock {
    override fun nowUtcEpochMs(): Long = now

    override fun currentUtcOffsetSeconds(): Int = 3600
}

private const val START_MS = 1_000_000_000L
private const val MINUTE = 60_000L

class DextroseRowControllerTest {
    private val clock = TestClock()
    private val meals = FakeDextroseMeals(clock)
    private val reading = MutableStateFlow<DextroseReading?>(DextroseReading(GlucoseValue.fromMgDl(60.0), START_MS))
    private val weight = MutableStateFlow<Double?>(4.0)
    private val ticks = MutableSharedFlow<Unit>(replay = 1).also { it.tryEmit(Unit) }
    private val savedWeights = CopyOnWriteArrayList<Double>()
    private val logged = CopyOnWriteArrayList<LogRecord>()
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val inputs = MutableStateFlow(inputs())

    private fun inputs() = DextroseInputs(reading.value, falling = false, forecast = emptyList())

    private fun controller() = DextroseRowController(
        scope = scope,
        sources = DextroseSources(
            inputs = inputs,
            weight = weight,
            saveWeight = { grams ->
                savedWeights += grams
                weight.value = grams
            },
            ticks = ticks,
        ),
        meals = meals,
        clock = clock,
        failures = AlertFailureLog(
            logger = object : Logger {
                override fun log(record: LogRecord) {
                    logged += record
                }
            },
            clock = clock,
            ids = object : IdGenerator {
                override fun nextId() = "trace-1"
            },
        ),
        mealName = "Dextrose",
    )

    private fun tick() {
        inputs.value = inputs()
        ticks.tryEmit(Unit)
    }

    private fun await(condition: () -> Boolean) = runBlocking {
        withTimeout(5_000) {
            while (!condition()) delay(5)
        }
    }

    private fun finish() = scope.cancel()

    @Test
    fun fastTapsMakeOneRecordWithAllTablets() {
        val controller = controller()
        meals.logGate = CompletableDeferred()
        repeat(5) { controller.onAddClick() }
        await { meals.logCalls == 1 }
        meals.logGate!!.complete(Unit)
        await { controller.state.value.count == 5 }

        assertEquals(1, meals.stored.size)
        assertEquals(1, meals.logCalls)
        assertEquals(5, meals.tablets("meal-1"))
        assertEquals(20.0, controller.state.value.totalGrams)
        finish()
    }

    @Test
    fun recordHoldsCarbohydrateAllSugarsAndKcalThroughTheDomainType() {
        val controller = controller()
        repeat(3) { controller.onAddClick() }
        await { controller.state.value.count == 3 }

        val component = meals.stored.getValue("meal-1").meal.components.single()
        assertEquals(12.0, component.totalMacros.carbsGrams)
        assertEquals(1.0, component.sugarsShare)
        assertEquals(0.0, component.totalMacros.proteinGrams)
        assertEquals(48.0, component.totalMacros.kcal)
        assertEquals("Dextrose", meals.stored.getValue("meal-1").meal.text)
        finish()
    }

    @Test
    fun tapAfterTenMinutesStartsANewRecord() {
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        clock.now += 10 * MINUTE + 1
        controller.onAddClick()
        await { meals.stored.size == 2 }

        assertEquals(1, meals.tablets("meal-1"))
        assertEquals(1, meals.tablets("meal-2"))
        finish()
    }

    @Test
    fun tapWithinTenMinutesRaisesTheSameRecord() {
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        clock.now += 10 * MINUTE
        controller.onAddClick()
        await { controller.state.value.count == 2 }

        assertEquals(1, meals.stored.size)
        finish()
    }

    @Test
    fun undoGoesDownToZeroAndDeletesTheRecord() {
        val controller = controller()
        repeat(3) { controller.onAddClick() }
        await { controller.state.value.count == 3 }
        controller.onUndoClick()
        await { controller.state.value.count == 2 }
        assertEquals(2, meals.tablets("meal-1"))
        controller.onUndoClick()
        controller.onUndoClick()
        await { controller.state.value.count == 0 && meals.stored.isEmpty() }

        assertTrue(meals.stored.isEmpty())
        finish()
    }

    @Test
    fun recordEditedByTheUserIsLeftAloneAndANewOneStarts() {
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        clock.now += MINUTE
        meals.stored["meal-1"] = meals.stored.getValue("meal-1").copy(updatedAtMs = clock.now)
        val edited = meals.stored.getValue("meal-1")
        clock.now += MINUTE
        controller.onAddClick()
        await { meals.stored.size == 2 }

        assertEquals(edited, meals.stored["meal-1"])
        assertEquals(0, meals.editCalls)
        assertEquals(1, meals.tablets("meal-2"))
        finish()
    }

    @Test
    fun recordDeletedByTheUserStartsANewOneAndUndoLeavesItAlone() {
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        meals.stored.remove("meal-1")
        controller.onUndoClick()
        await { controller.state.value.count == 0 }
        controller.onAddClick()
        await { meals.stored.size == 1 && controller.state.value.count == 1 }

        assertEquals(0, meals.editCalls)
        assertEquals(2, meals.logCalls)
        finish()
    }

    @Test
    fun undoLeavesARecordEditedByTheUserAlone() {
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        clock.now += MINUTE
        meals.stored["meal-1"] = meals.stored.getValue("meal-1").copy(updatedAtMs = clock.now)
        controller.onUndoClick()
        await { controller.state.value.count == 0 }

        assertEquals(1, meals.stored.size)
        assertEquals(0, meals.editCalls)
        finish()
    }

    @Test
    fun storageFailureIsShownAndTheServiceLogsItOnce() {
        val controller = controller()
        meals.failure = DomainError.Storage(IllegalStateException("disk"))
        controller.onAddClick()
        await { controller.state.value.storageError }

        assertTrue(logged.isEmpty())
        assertEquals(0, controller.state.value.count)
        meals.failure = null
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        assertFalse(controller.state.value.storageError)
        finish()
    }

    @Test
    fun failureOutsideTheServicesIsLoggedOnceWithoutValues() {
        val controller = controller()
        meals.failure = IllegalStateException("secret 4.0 g")
        controller.onAddClick()
        await { controller.state.value.storageError }

        assertEquals(1, logged.size)
        assertEquals("dextrose.write_failed", logged.single().eventCode.value)
        assertFalse(logged.single().toString().contains("4.0"))
        finish()
    }

    @Test
    fun noWeightLogsNothingAndTheFirstSaveLogsOneTablet() {
        weight.value = null
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.weightDialog }

        assertEquals(0, meals.logCalls)
        controller.onWeightSaved(3.5)
        await { controller.state.value.count == 1 }

        assertEquals(listOf(3.5), savedWeights.toList())
        assertFalse(controller.state.value.weightDialog)
        assertEquals(3.5, meals.stored.getValue("meal-1").meal.components.single().macrosPerUnit.carbsGrams)
        assertEquals(1, meals.tablets("meal-1"))
        finish()
    }

    @Test
    fun invalidWeightIsNotSavedAndLogsNothing() {
        weight.value = null
        val controller = controller()
        controller.onAddClick()
        await { controller.state.value.weightDialog }
        controller.onWeightSaved(25.0)
        controller.onWeightSaved(0.0)
        controller.onWeightDismissed()
        await { !controller.state.value.weightDialog }

        assertTrue(savedWeights.isEmpty())
        assertEquals(0, meals.logCalls)
        assertNull(controller.state.value.tabletGrams)
        finish()
    }

    @Test
    fun rowHidesWhenTheReadingGoesStaleWithoutANewReadingButStaysWhileCounting() {
        val controller = controller()
        await { controller.state.value.visible }
        clock.now += 21 * MINUTE
        tick()
        await { !controller.state.value.visible }

        reading.value = DextroseReading(GlucoseValue.fromMgDl(60.0), clock.now)
        tick()
        await { controller.state.value.visible }
        controller.onAddClick()
        await { controller.state.value.count == 1 }
        reading.value = DextroseReading(GlucoseValue.fromMgDl(110.0), clock.now)
        tick()
        assertTrue(controller.state.value.visible)
        clock.now += 10 * MINUTE + 1
        tick()
        await { !controller.state.value.visible }
        assertEquals(0, controller.state.value.count)
        finish()
    }

    @Test
    fun weightChangedInSettingsIsSavedAndLogsNothing() {
        val controller = controller()
        controller.onWeightSaved(5.0, logTablet = false)
        await { savedWeights.isNotEmpty() }

        assertEquals(listOf(5.0), savedWeights.toList())
        assertEquals(0, meals.logCalls)
        finish()
    }
}
