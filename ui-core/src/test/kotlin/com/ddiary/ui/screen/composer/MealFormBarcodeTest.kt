package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.domain.DomainError
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.barcode.BarcodeScanResult
import com.ddiary.ui.barcode.MealBarcodeSupport
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.math.abs

/** T04.34: "Scan barcode" in the Label sheet, with fakes for the scanner, the Open Food Facts lookup and the note. */
class MealFormBarcodeTest {
    private class Rig(
        val h: MealControllerHarness,
        val scanner: FakeBarcodeScanner,
        val lookup: FakeBarcodeLookup,
        val note: FakeBarcodeNoteStore,
    )

    private fun TestScope.rig(): Rig {
        val scanner = FakeBarcodeScanner()
        val lookup = FakeBarcodeLookup()
        val note = FakeBarcodeNoteStore()
        val h = createMealHarness(this).withBarcode(MealBarcodeSupport(scanner, lookup, note))
        h.controller.onOpened(showFavourites = false)
        h.controller.onLabelSheetOpened()
        advanceUntilIdle()
        return Rig(h, scanner, lookup, note)
    }

    private fun Rig.scan() = h.controller.onBarcodeScanClicked()

    @Test
    fun aFoundProductIsOneBarcodeComponentPer100GramsThatOpensForTheWeight() = runMealFormTest {
        val r = rig()

        r.scan()
        advanceUntilIdle()

        val draft = r.h.meal.components.single()
        assertEquals("Cola", draft.nameText)
        assertEquals(NaturalUnit.G, draft.unit)
        assertEquals("100", draft.countText)
        assertEquals(MacroSource.BARCODE, draft.macroSource)
        assertTrue(draft.per100g)
        assertEquals("10.6", draft.carbsText)
        assertEquals(draft.key, r.h.meal.expandedKey)
        assertTrue(abs(r.h.meal.totalMacros.carbsGrams - 10.6) < 1e-9)
        assertFalse(r.h.meal.barcode.sheetOpen)
        assertEquals(listOf(COLA_BARCODE), r.lookup.requested.map { it.value })
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun aFoundProductWithAPackageServingPrefillsThatServingAndKeepsMacrosPer100Grams() = runMealFormTest {
        val r = rig()
        r.lookup.result = BarcodeLookupResult.Found(cola().copy(servingSizeGrams = 30.0))

        r.scan()
        advanceUntilIdle()

        val draft = r.h.meal.components.single()
        assertEquals("30", draft.countText)
        assertEquals(NaturalUnit.G, draft.unit)
        assertTrue(draft.per100g)
        assertEquals("10.6", draft.carbsText)
        assertTrue(abs(r.h.meal.totalMacros.carbsGrams - 3.18) < 1e-9)
    }

    @Test
    fun aProductWithSugarsFillsTheSugarsFieldPer100GramsAndSavesTheShare() = runMealFormTest {
        val r = rig()
        r.lookup.result = BarcodeLookupResult.Found(cola().copy(sugarsPer100g = 5.3))

        r.scan()
        advanceUntilIdle()

        val draft = r.h.meal.components.single()
        assertEquals("5.3", draft.sugarsText)
        assertEquals(0.5, requireNotNull(draft.toMealComponentOrNull()?.sugarsShare), 1e-9)
    }

    @Test
    fun aProductWithoutSugarsLeavesThemUnknown() = runMealFormTest {
        val r = rig()

        r.scan()
        advanceUntilIdle()

        val draft = r.h.meal.components.single()
        assertEquals("", draft.sugarsText)
        assertNull(draft.toMealComponentOrNull()?.sugarsShare)
    }

    @Test
    fun anIncompleteOrUnknownProductShowsTheNotFoundNoteAndAddsNothing() = runMealFormTest {
        val r = rig()
        for (result in listOf(BarcodeLookupResult.Incomplete, BarcodeLookupResult.NotFound)) {
            r.lookup.result = result

            r.scan()
            advanceUntilIdle()

            assertTrue(r.h.meal.components.isEmpty())
            assertEquals(COLA_BARCODE, r.h.meal.barcode.notFound)
            assertTrue(r.h.meal.barcode.sheetOpen)
            assertFalse(r.h.meal.barcode.busy)
        }
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun aLookupErrorIsLoggedOnceWithoutTheBarcodeAndKeepsTheForm() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")
        r.lookup.result = BarcodeLookupResult.Error(DomainError.Network(IOException("Open Food Facts request failed")))

        r.scan()
        advanceUntilIdle()

        assertEquals(COLA_BARCODE, r.h.meal.barcode.notFound)
        assertEquals("pea soup", r.h.meal.search.query)
        val record = r.h.logger.records.single()
        assertEquals(LogEventCode("ui.barcode_lookup_failed"), record.eventCode)
        assertFalse(record.toString().contains(COLA_BARCODE))
    }

    @Test
    fun aThrowingLookupIsLoggedOnceAndTreatedAsNotFound() = runMealFormTest {
        val r = rig()
        r.lookup.failure = IllegalStateException("boom $COLA_BARCODE")

        r.scan()
        advanceUntilIdle()

        assertEquals(COLA_BARCODE, r.h.meal.barcode.notFound)
        assertEquals(LogEventCode("ui.barcode_lookup_failed"), r.h.logger.records.single().eventCode)
        assertFalse(r.h.logger.records.single().toString().contains(COLA_BARCODE))
    }

    @Test
    fun aClosedScannerChangesNothingAndSendsNothing() = runMealFormTest {
        val r = rig()
        r.scanner.next = BarcodeScanResult.Cancelled

        r.scan()
        advanceUntilIdle()

        assertTrue(r.lookup.requested.isEmpty())
        assertNull(r.h.meal.barcode.notFound)
        assertFalse(r.h.meal.barcode.busy)
        assertTrue(r.h.meal.barcode.sheetOpen)
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun aFailedScannerIsLoggedOnceAndSendsNothing() = runMealFormTest {
        val r = rig()
        r.scanner.next = BarcodeScanResult.Failed(IOException("scanner unavailable"))

        r.scan()
        advanceUntilIdle()

        assertTrue(r.lookup.requested.isEmpty())
        assertEquals(LogEventCode("ui.barcode_scan_failed"), r.h.logger.records.single().eventCode)
        assertFalse(r.h.meal.barcode.busy)
    }

    @Test
    fun textThatIsNoBarcodeIsNeverSentToTheLookup() = runMealFormTest {
        val r = rig()
        r.scanner.next = BarcodeScanResult.Scanned("https://example.com/?q=1")

        r.scan()
        advanceUntilIdle()

        assertTrue(r.lookup.requested.isEmpty())
        assertTrue(r.h.meal.barcode.unreadable)
        assertNull(r.h.meal.barcode.notFound)
        assertTrue(r.h.meal.components.isEmpty())
    }

    @Test
    fun aThrowingScannerIsLoggedAsAScanFailureAndSendsNothing() = runMealFormTest {
        val r = rig()
        r.scanner.failure = IllegalStateException("scanner crashed")

        r.scan()
        advanceUntilIdle()

        assertTrue(r.lookup.requested.isEmpty())
        assertEquals(LogEventCode("ui.barcode_scan_failed"), r.h.logger.records.single().eventCode)
        assertFalse(r.h.meal.barcode.busy)
    }

    @Test
    fun theOpenFoodFactsNoteIsOnTheSheetBeforeTheFirstLookupAndOnlyOnce() = runMealFormTest {
        val r = rig()
        assertTrue(r.h.meal.barcode.noteVisible)
        assertEquals(0, r.note.marked)
        r.lookup.gate = CompletableDeferred()

        r.scan()
        advanceUntilIdle()

        assertEquals(1, r.lookup.requested.size)
        assertEquals(1, r.note.marked)
        r.lookup.gate?.complete(Unit)
        advanceUntilIdle()

        r.h.controller.onLabelSheetOpened()
        advanceUntilIdle()
        assertFalse(r.h.meal.barcode.noteVisible)
        r.lookup.gate = null
        r.scan()
        advanceUntilIdle()

        assertEquals(1, r.note.marked)
        assertEquals(2, r.lookup.requested.size)
    }

    @Test
    fun aCancelledOrStaleScanDoesNotConsumeTheNote() = runMealFormTest {
        val r = rig()
        r.scanner.next = BarcodeScanResult.Cancelled
        r.scan()
        advanceUntilIdle()
        assertEquals(0, r.note.marked)

        r.scanner.next = BarcodeScanResult.Scanned(COLA_BARCODE)
        r.scanner.gate = CompletableDeferred()
        r.scan()
        advanceUntilIdle()
        r.h.controller.onLabelSheetDismissed()
        r.scanner.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(0, r.note.marked)
        assertTrue(r.lookup.requested.isEmpty())
        r.h.controller.onLabelSheetOpened()
        advanceUntilIdle()
        assertTrue(r.h.meal.barcode.noteVisible)
    }

    @Test
    fun withoutPlayServicesTheScanDoesNothing() = runMealFormTest {
        val r = rig()
        r.scanner.available = false

        r.scan()
        advanceUntilIdle()

        assertEquals(0, r.scanner.scans)
        assertFalse(r.h.meal.barcode.busy)
    }

    @Test
    fun dismissingTheSheetOrClosingTheFormDropsALateResult() = runMealFormTest {
        val r = rig()
        r.lookup.gate = CompletableDeferred()
        r.scan()
        advanceUntilIdle()
        r.h.controller.onLabelSheetDismissed()
        r.lookup.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(r.h.meal.components.isEmpty())

        r.h.controller.onLabelSheetOpened()
        r.lookup.gate = CompletableDeferred()
        r.scan()
        advanceUntilIdle()
        r.h.controller.onClosed()
        r.lookup.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.meal.components.isEmpty())
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun anotherScanIsIgnoredWhileOneRuns() = runMealFormTest {
        val r = rig()
        r.lookup.gate = CompletableDeferred()

        r.scan()
        advanceUntilIdle()
        r.scan()
        advanceUntilIdle()

        assertEquals(1, r.scanner.scans)
        r.lookup.gate?.complete(Unit)
    }
}
