package com.ddiary.diary

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class InsulinEntryServiceImportTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val repository = FakeInsulinRepository()
    private val traceId = TraceId("trace-1")
    private val eventTime = EventTime(utcEpochMs = 1_699_999_000_000L, utcOffsetSeconds = 7_200)
    private val entries = listOf(
        entry("fiasp", "Fiasp", InsulinCategory.BOLUS, isBuiltIn = true),
        entry("humalog", "Humalog", InsulinCategory.BOLUS, isBuiltIn = true),
        entry("lantus", "Lantus", InsulinCategory.BASAL, isBuiltIn = true),
        entry("custom-bolus", "Ünit Bolus", InsulinCategory.BOLUS, isBuiltIn = false),
        entry("hidden-bolus", "Hidden Bolus", InsulinCategory.BOLUS, isBuiltIn = false, isHidden = true),
        entry("custom-basal", "Тресиба", InsulinCategory.BASAL, isBuiltIn = false),
    )
    private val catalog = FixedInsulinCatalogRepository(entries)
    private val service = serviceWith(catalog)

    private fun serviceWith(catalogRepository: InsulinCatalogRepository): InsulinEntryService =
        InsulinEntryService(
            repository = repository,
            catalogRepository = catalogRepository,
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, repository),
            clock = clock,
            idGenerator = idGenerator,
            logger = logger,
        )

    @Test
    fun importsBolusMatchingVisibleCatalogProductTrimmedAndCaseInsensitively() = runTest {
        val event = active(
            externalId = "ext-1",
            revision = 3,
            kind = InsulinKind.BOLUS,
            product = "  fiasp ",
            units = 4.5,
        )

        val result = service.importBatch(listOf(event), traceId)

        assertEquals(InsulinImportResult(written = 1, ignored = 0, skipped = 0), result)
        assertEquals(1, repository.importBatches.size)
        val record = (repository.importBatches.single().single() as InsulinImportWrite.Active).record
        assertEquals("id-1", record.id)
        assertEquals("fiasp", record.insulinId)
        assertEquals(InsulinCategory.BOLUS, record.category)
        assertEquals(InsulinUnits(4.5), record.dose)
        assertEquals(eventTime, record.eventTime)
        assertNull(record.injectionSite)
        assertNull(record.injectionSide)
        assertFalse(record.isAirShot)
        assertEquals(SourceId.LOCAL_COMPANION, record.source)
        assertEquals("ext-1", record.externalId)
        assertEquals(3, record.sourceRevision)
        assertEquals(clock.epochMs, record.updatedAtMs)
        assertEquals(listOf(record), repository.saved)
        assertTrue(repository.latestRequests.isEmpty())
        assertEquals(0, repository.duplicateChecks)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun productMatchIsUnicodeSafeForNonAsciiCatalogNames() = runTest {
        service.importBatch(
            listOf(active(product = "  ÜNIT BOLUS ", kind = InsulinKind.BOLUS, externalId = "bolus")),
            traceId,
        )
        service.importBatch(
            listOf(active(product = "ТРЕСИБА", kind = InsulinKind.BASAL, externalId = "basal")),
            traceId,
        )

        val records = repository.saved
        assertEquals(listOf("custom-bolus", "custom-basal"), records.map { it.insulinId })
        assertEquals(listOf(InsulinCategory.BOLUS, InsulinCategory.BASAL), records.map { it.category })
    }

    @Test
    fun nameMatchIsScopedToTheDoseCategory() = runTest {
        val result = service.importBatch(
            listOf(
                active(product = "  LANTUS ", kind = InsulinKind.BOLUS, externalId = "bolus-with-basal-name"),
                active(product = "fiasp", kind = InsulinKind.BASAL, externalId = "basal-with-bolus-name"),
                active(product = "  Lantus ", kind = InsulinKind.BASAL, externalId = "basal-match"),
                active(product = "fiasp", kind = InsulinKind.BOLUS, externalId = "bolus-match"),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 4, ignored = 0, skipped = 0, unmatchedProduct = 2), result)
        assertEquals(
            listOf(
                "fiasp" to InsulinCategory.BOLUS,
                "lantus" to InsulinCategory.BASAL,
                "lantus" to InsulinCategory.BASAL,
                "fiasp" to InsulinCategory.BOLUS,
            ),
            repository.saved.map { it.insulinId to it.category },
        )
    }

    @Test
    fun storesRawUnitsWithoutDisplayRounding() = runTest {
        val rawUnits = 4.123456789

        service.importBatch(
            listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1", units = rawUnits)),
            traceId,
        )

        assertEquals(rawUnits, repository.saved.single().dose.units)
    }

    @Test
    fun unknownProductFallsBackToMostRecentlyUsedInsulinOfTheCategory() = runTest {
        repository.latestByCategory[InsulinCategory.BOLUS] = "humalog"
        repository.latestByCategory[InsulinCategory.BASAL] = "lantus"

        val result = service.importBatch(
            listOf(
                active(product = "Unknown Rapid", kind = InsulinKind.BOLUS, externalId = "bolus"),
                active(product = "Unknown Basal", kind = InsulinKind.BASAL, externalId = "basal"),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 2, ignored = 0, skipped = 0, unmatchedProduct = 2), result)
        assertEquals(
            listOf(
                "humalog" to InsulinCategory.BOLUS,
                "lantus" to InsulinCategory.BASAL,
            ),
            repository.saved.map { it.insulinId to it.category },
        )
        assertEquals(listOf(InsulinCategory.BOLUS, InsulinCategory.BASAL), repository.latestRequests)
    }

    @Test
    fun fallsBackToFirstBuiltInOfTheCategoryWhenNothingWasUsedYet() = runTest {
        service.importBatch(
            listOf(
                active(product = "Unknown Rapid", kind = InsulinKind.BOLUS, externalId = "bolus"),
                active(product = "Unknown Basal", kind = InsulinKind.BASAL, externalId = "basal"),
            ),
            traceId,
        )

        assertEquals(listOf("fiasp", "lantus"), repository.saved.map { it.insulinId })
        assertEquals(
            listOf(InsulinCategory.BOLUS, InsulinCategory.BASAL),
            repository.saved.map { it.category },
        )
    }

    @Test
    fun hiddenProductMatchIsNotAMatchAndUsesTheDefaultRule() = runTest {
        repository.latestByCategory[InsulinCategory.BOLUS] = "humalog"

        service.importBatch(
            listOf(active(product = "hidden bolus", kind = InsulinKind.BOLUS, externalId = "ext-1")),
            traceId,
        )

        assertEquals("humalog", repository.saved.single().insulinId)
        assertEquals(listOf(InsulinCategory.BOLUS), repository.latestRequests)
    }

    @Test
    fun primeIsStoredAsAnAirShotUsingTheMatchedProductCategory() = runTest {
        val result = service.importBatch(
            listOf(
                active(product = "Тресиба", kind = InsulinKind.PRIME, externalId = "matched"),
                active(product = "unknown prime", kind = InsulinKind.PRIME, externalId = "fallback"),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 2, ignored = 0, skipped = 0, unmatchedProduct = 1), result)
        val records = repository.saved
        assertEquals("custom-basal", records[0].insulinId)
        assertEquals(InsulinCategory.BASAL, records[0].category)
        assertTrue(records[0].isAirShot)
        assertEquals("fiasp", records[1].insulinId)
        assertEquals(InsulinCategory.BOLUS, records[1].category)
        assertTrue(records[1].isAirShot)
    }

    @Test
    fun unmatchedPrimeResolvesAsBolusDefaultWithAirShotEvenWhenBasalHasARecentInsulin() = runTest {
        repository.latestByCategory[InsulinCategory.BASAL] = "lantus"
        repository.latestByCategory[InsulinCategory.BOLUS] = "humalog"

        val result = service.importBatch(
            listOf(active(product = "unknown prime", kind = InsulinKind.PRIME, externalId = "prime")),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 1, ignored = 0, skipped = 0, unmatchedProduct = 1), result)
        val record = repository.saved.single()
        assertEquals("humalog", record.insulinId)
        assertEquals(InsulinCategory.BOLUS, record.category)
        assertTrue(record.isAirShot)
    }

    @Test
    fun eventWithNoResolvableInsulinIsSkippedAndCounted() = runTest {
        val emptyCatalogService = serviceWith(FixedInsulinCatalogRepository(emptyList()))

        val result = emptyCatalogService.importBatch(
            listOf(
                active(product = "Unknown Rapid", kind = InsulinKind.BOLUS, externalId = "bolus"),
                active(product = "Unknown Basal", kind = InsulinKind.BASAL, externalId = "basal"),
                active(product = "Unknown Prime", kind = InsulinKind.PRIME, externalId = "prime"),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 0, ignored = 0, skipped = 3, unmatchedProduct = 0), result)
        assertTrue(repository.saved.isEmpty())
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun unmatchedProductCountsOnlyActiveEventsWrittenWithTheDefault() = runTest {
        val result = service.importBatch(
            listOf(
                active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "matched-bolus"),
                active(product = "Unknown Rapid", kind = InsulinKind.BOLUS, externalId = "unmatched-bolus"),
                active(product = "Lantus", kind = InsulinKind.BASAL, externalId = "matched-basal"),
                active(product = "Unknown Basal", kind = InsulinKind.BASAL, externalId = "unmatched-basal"),
                active(product = "Unknown Rapid", kind = InsulinKind.BOLUS, externalId = "zero", units = 0.0),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 4, ignored = 0, skipped = 1, unmatchedProduct = 2), result)
    }

    @Test
    fun importsNeverRunTheDuplicatePromptOrLookup() = runTest {
        repository.existing += InsulinTestHarness(repository = repository).existing()

        service.importBatch(
            listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1", units = 4.0)),
            traceId,
        )

        assertEquals(0, repository.duplicateChecks)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun activeEventMoreThanSixtySecondsAheadIsSkippedAndCounted() = runTest {
        val allowed = active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "allowed").copy(
            eventTime = EventTime(utcEpochMs = clock.epochMs + 60_000, utcOffsetSeconds = 0),
        )
        val future = active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "future").copy(
            eventTime = EventTime(utcEpochMs = clock.epochMs + 60_001, utcOffsetSeconds = 0),
        )

        val result = service.importBatch(listOf(future, allowed), traceId)

        assertEquals(InsulinImportResult(written = 1, ignored = 0, skipped = 1), result)
        assertEquals(listOf("allowed"), repository.saved.map { it.externalId })
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun zeroUnitEventIsSkippedAndCounted() = runTest {
        val result = service.importBatch(
            listOf(
                active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "zero", units = 0.0),
                active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "valid"),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 1, ignored = 0, skipped = 1), result)
        assertEquals(listOf("valid"), repository.saved.map { it.externalId })
    }

    @Test
    fun deletedEventMapsToSourceDeletionWithClockTimestamps() = runTest {
        service.importBatch(
            listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1", revision = 1)),
            traceId,
        )
        val event = InsulinSourceEvent.Deleted(
            source = SourceId.LOCAL_COMPANION,
            externalId = "ext-1",
            sourceRevision = 4,
            eventTime = eventTime,
        )

        val result = service.importBatch(listOf(event), traceId)

        assertEquals(InsulinImportResult(written = 1, ignored = 0, skipped = 0), result)
        assertEquals(
            InsulinImportWrite.Deleted(
                source = SourceId.LOCAL_COMPANION,
                externalId = "ext-1",
                sourceRevision = 4,
                updatedAtMs = clock.epochMs,
                deletedAtMs = clock.epochMs,
            ),
            repository.importBatches.last().single(),
        )
        assertTrue(repository.observeDosesFrom(0).first().isEmpty())
    }

    @Test
    fun mixedBatchCountsWrittenIgnoredAndSkipped() = runTest {
        service.importBatch(
            listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1", revision = 1)),
            traceId,
        )
        clock.epochMs += 1_000
        val result = service.importBatch(
            listOf(
                active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1", revision = 1, units = 6.0),
                active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "bad", units = 0.0),
                active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-2", revision = 1, units = 5.0),
            ),
            traceId,
        )

        assertEquals(InsulinImportResult(written = 1, ignored = 1, skipped = 1, unmatchedProduct = 0), result)
    }

    @Test
    fun allSkippedOrEmptyBatchReturnsCountsWithoutTouchingTheRepository() = runTest {
        assertEquals(
            InsulinImportResult(written = 0, ignored = 0, skipped = 1),
            service.importBatch(
                listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "zero", units = 0.0)),
                traceId,
            ),
        )
        assertEquals(
            InsulinImportResult(written = 0, ignored = 0, skipped = 0),
            service.importBatch(emptyList(), traceId),
        )
        assertTrue(repository.importBatches.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun storageFailureLogsOnceWithoutHealthDataAndSurfacesAsStorage() = runTest {
        val cause = IllegalStateException("could not store 6.5 U Тресиба")
        repository.failure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.importBatch(
                listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1", units = 6.5)),
                traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("6.5"))
        assertFalse(rendered.contains("Тресиба"))
        assertFalse(rendered.contains("could not store"))
    }

    @Test
    fun unexpectedFailureDuringCatalogResolutionLogsOnceAsStorage() = runTest {
        val cause = IllegalStateException("latest lookup failed with dose 6.5")
        repository.latestFailure = cause

        val error = assertFailsWith<DomainError.Storage> {
            service.importBatch(
                listOf(active(product = "Unknown", kind = InsulinKind.BOLUS, externalId = "ext-1", units = 6.5)),
                traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals("diary.insulin_write_failed", record.eventCode.value)
        assertFalse(record.toString().contains("6.5"))
    }

    @Test
    fun catalogReadFailureLogsOnceWithoutProductNameAndSurfacesAsStorage() = runTest {
        val cause = IllegalStateException("catalog read failed for Тресиба")
        val failingCatalog = FixedInsulinCatalogRepository(entries, failure = cause)
        val failingService = serviceWith(failingCatalog)

        val error = assertFailsWith<DomainError.Storage> {
            failingService.importBatch(
                listOf(active(product = "Тресиба", kind = InsulinKind.BASAL, externalId = "ext-1")),
                traceId,
            )
        }

        assertSame(cause, error.cause)
        val record = logger.records.single()
        assertEquals(traceId, record.traceId)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("diary.insulin_write_failed", record.eventCode.value)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        val rendered = record.toString()
        assertFalse(rendered.contains("Тресиба"))
        assertFalse(rendered.contains("catalog read failed"))
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun catalogReadCancellationRethrowsWithoutLoggingOrWrapping() = runTest {
        val failingCatalog = FixedInsulinCatalogRepository(
            entries,
            failure = CancellationException("catalog cancelled"),
        )
        val failingService = serviceWith(failingCatalog)

        assertFailsWith<CancellationException> {
            failingService.importBatch(
                listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1")),
                traceId,
            )
        }

        assertTrue(logger.records.isEmpty())
        assertTrue(repository.importBatches.isEmpty())
    }

    @Test
    fun rethrowsCancellationWithoutLoggingOrWrapping() = runTest {
        repository.failure = CancellationException("collector cancelled")

        assertFailsWith<CancellationException> {
            service.importBatch(
                listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1")),
                traceId,
            )
        }

        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun rethrowsFatalErrorWithoutLoggingOrWrapping() = runTest {
        repository.failure = AssertionError("fatal")

        assertFailsWith<AssertionError> {
            service.importBatch(
                listOf(active(product = "Fiasp", kind = InsulinKind.BOLUS, externalId = "ext-1")),
                traceId,
            )
        }

        assertTrue(logger.records.isEmpty())
    }

    private fun active(
        product: String,
        kind: InsulinKind,
        externalId: String,
        revision: Long? = 1,
        units: Double = 4.5,
    ): InsulinSourceEvent.Active = InsulinSourceEvent.Active(
        source = SourceId.LOCAL_COMPANION,
        externalId = externalId,
        sourceRevision = revision,
        eventTime = eventTime,
        units = InsulinUnits(units),
        kind = kind,
        product = product,
    )

    private fun entry(
        id: String,
        name: String,
        category: InsulinCategory,
        isBuiltIn: Boolean,
        isHidden: Boolean = false,
    ): InsulinCatalogEntry = InsulinCatalogEntry(
        id = id,
        name = name,
        category = category,
        onset = null,
        peak = null,
        totalDuration = null,
        isBuiltIn = isBuiltIn,
        isHidden = isHidden,
    )
}
