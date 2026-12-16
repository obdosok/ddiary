package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.PullBatch
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucoseSourceEvent
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinKind
import com.ddiary.domain.insulin.InsulinSourceEvent
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealSourceEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SyncSourceUseCaseTest {
    private val clock = FakeClock(epochMs = 1_000)
    private val source = SourceId.LOCAL_COMPANION
    private val traceId = TraceId("trace-sync")
    private val eventTime = EventTime(utcEpochMs = 990, utcOffsetSeconds = 0)
    private val idGenerator = SequentialIdGenerator()
    private val logger = FakeLogger()
    private val glucoseRepository = FakeGlucoseRepository()
    private val insulinRepository = FakeInsulinRepository()
    private val mealRepository = FakeMealRepository()
    private val catalogRepository = FixedInsulinCatalogRepository(
        listOf(
            InsulinCatalogEntry(
                id = "fiasp",
                name = "Fiasp",
                category = InsulinCategory.BOLUS,
                onset = null,
                peak = null,
                totalDuration = null,
                isBuiltIn = true,
                isHidden = false,
            ),
        ),
    )
    private val router = IngestionRouter(
        glucose = GlucoseEntryService(glucoseRepository, clock, idGenerator, logger),
        insulin = InsulinEntryService(
            repository = insulinRepository,
            catalogRepository = catalogRepository,
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, insulinRepository),
            clock = clock,
            idGenerator = idGenerator,
            logger = logger,
        ),
        meal = MealEntryService(mealRepository, clock, idGenerator, logger),
    )
    private val pullSource = FakePullSource<TestCursor>()
    private val codec = TestCursorCodec()
    private val cursors = FakeSyncCursorRepository()

    @Test
    fun pagesToTheEndSavingCursorAfterEachPage() = runTest {
        pullSource.enqueuePage(
            PullBatch(
                events = listOf(glucose("g1"), insulin("i1", product = "Unknown Rapid")),
                nextCursor = TestCursor("c1", "install-1"),
                hasMore = true,
                skipped = 2,
            ),
        )
        pullSource.enqueuePage(
            PullBatch(
                events = listOf(meal("m1")),
                nextCursor = TestCursor("c2", "install-1"),
                hasMore = false,
                skipped = 1,
            ),
        )
        val cursorAtFetch = mutableListOf<String?>()
        pullSource.onFetch = { cursorAtFetch += cursors.find(source)?.cursorValue }
        val useCase = useCase(this)

        val result = useCase(traceId)

        assertEquals(SyncResult.Synced(pages = 2, written = 3, ignored = 0, skipped = 3, unmatchedProduct = 1), result)
        assertEquals(listOf(null, "c1"), cursorAtFetch)
        assertEquals(listOf(null, TestCursor("c1", "install-1")), pullSource.requestedCursors)
        assertEquals(listOf("c1", "c2", "c2"), cursors.saved.map { it.cursorValue })
        val row = requireRow()
        assertEquals("c2", row.cursorValue)
        assertEquals("install-1", row.pinnedSourceId)
        assertEquals("synced", row.resultCode)
        assertEquals(1_000, row.lastAttemptAtMs)
        assertEquals(1_000, row.lastSuccessAtMs)
        assertEquals(1_000, row.updatedAtMs)
    }

    @Test
    fun failureOnPageTwoKeepsPageOneCursorAndReturnsUnreachable() = runTest {
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = true))
        pullSource.enqueueFailure(DomainError.Network(RuntimeException("offline")))
        val useCase = useCase(this)

        val result = useCase(traceId)

        assertEquals(SyncResult.Unreachable, result)
        val row = requireRow()
        assertEquals("c1", row.cursorValue)
        assertEquals("unreachable", row.resultCode)
        assertEquals(1_000, row.lastAttemptAtMs)
        assertNull(row.lastSuccessAtMs)
        assertEquals(listOf(null, TestCursor("c1", null)), pullSource.requestedCursors)
        assertEquals(1, glucoseRepository.importBatches.size)
    }

    @Test
    fun failureOnPageTwoReturnsFailedForOtherDomainErrors() = runTest {
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = true))
        pullSource.enqueueFailure(DomainError.Unauthorized())
        val useCase = useCase(this)

        val result = useCase(traceId)

        assertEquals(SyncResult.Failed, result)
        val row = requireRow()
        assertEquals("c1", row.cursorValue)
        assertEquals("failed", row.resultCode)
    }

    @Test
    fun replayingAPageAfterAFailureChangesNothing() = runTest {
        val pageTwo = page(listOf(glucose("g2")), next = "c2", hasMore = false)
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = true))
        pullSource.enqueuePage(pageTwo)
        cursors.saveFailureFor = { row ->
            if (row.cursorValue == "c2") DomainError.Storage(RuntimeException("disk")) else null
        }
        val useCase = useCase(this)

        assertEquals(SyncResult.Failed, useCase(traceId))
        assertEquals("c1", requireRow().cursorValue)
        assertEquals(2, glucoseRepository.importBatches.size)

        cursors.saveFailureFor = { null }
        pullSource.enqueuePage(pageTwo)
        val replayed = useCase(traceId)

        assertEquals(
            SyncResult.Synced(pages = 1, written = 0, ignored = 1, skipped = 0, unmatchedProduct = 0),
            replayed,
        )
        assertEquals("c2", requireRow().cursorValue)
        assertEquals(
            listOf(null, TestCursor("c1", null), TestCursor("c1", null)),
            pullSource.requestedCursors,
        )
        assertEquals(
            setOf("g1", "g2"),
            glucoseRepository.observeReadings().first().map { it.externalId }.toSet(),
        )
        assertEquals(2, glucoseRepository.observeReadings().first().size)
    }

    @Test
    fun concurrentCallsJoinTheRunningSync() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var fetches = 0
        pullSource.onFetch = {
            fetches++
            if (fetches == 1) {
                started.complete(Unit)
                release.await()
            }
        }
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = false))
        val useCase = useCase(this)

        val first = async { useCase(traceId) }
        started.await()
        val second = async { useCase(traceId) }
        runCurrent()
        release.complete(Unit)

        val expected = SyncResult.Synced(pages = 1, written = 1, ignored = 0, skipped = 0, unmatchedProduct = 0)
        assertEquals(expected, first.await())
        assertEquals(expected, second.await())
        assertEquals(1, pullSource.requestedCursors.size)
    }

    @Test
    fun newInstallationStopsSyncAndConfirmationResetsTheCursorForTheNextFetch() = runTest {
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = false, pinned = "install-1"))
        val useCase = useCase(this)
        assertEquals(
            SyncResult.Synced(pages = 1, written = 1, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )
        clock.epochMs = 2_000
        pullSource.enqueueNewInstallation()

        assertEquals(SyncResult.NewSourceInstallation, useCase(traceId))

        val stopped = requireRow()
        assertEquals("c1", stopped.cursorValue)
        assertEquals("install-1", stopped.pinnedSourceId)
        assertEquals(2_000, stopped.lastAttemptAtMs)
        assertEquals(1_000, stopped.lastSuccessAtMs)
        assertEquals("new_installation", stopped.resultCode)
        assertEquals(2_000, stopped.updatedAtMs)

        clock.epochMs = 3_000
        ConfirmNewSourceInstallationUseCase(cursors, clock)(source)

        val confirmed = requireRow()
        assertEquals("", confirmed.cursorValue)
        assertNull(confirmed.pinnedSourceId)
        assertEquals(2_000, confirmed.lastAttemptAtMs)
        assertEquals(1_000, confirmed.lastSuccessAtMs)
        assertEquals(3_000, confirmed.updatedAtMs)
        assertEquals(1, glucoseRepository.observeReadings().first().size)

        clock.epochMs = 4_000
        pullSource.enqueuePage(page(emptyList(), next = "new1", hasMore = false, pinned = "install-new"))
        assertEquals(
            SyncResult.Synced(pages = 1, written = 0, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )

        assertEquals(
            listOf(
                null,
                TestCursor("c1", "install-1"),
                null,
            ),
            pullSource.requestedCursors,
        )
        val resumed = requireRow()
        assertEquals("new1", resumed.cursorValue)
        assertEquals("install-new", resumed.pinnedSourceId)
    }

    @Test
    fun statusRecordFieldsForEachResultCodePreserveLastSuccess() = runTest {
        val useCase = useCase(this)
        pullSource.enqueuePage(page(emptyList(), next = "c1", hasMore = false))

        assertEquals(
            SyncResult.Synced(pages = 1, written = 0, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )
        var row = requireRow()
        assertEquals(1_000, row.lastAttemptAtMs)
        assertEquals(1_000, row.lastSuccessAtMs)
        assertEquals("synced", row.resultCode)

        clock.epochMs = 2_000
        pullSource.enqueueFailure(DomainError.Network(RuntimeException("offline")))
        assertEquals(SyncResult.Unreachable, useCase(traceId))
        row = requireRow()
        assertEquals(2_000, row.lastAttemptAtMs)
        assertEquals(1_000, row.lastSuccessAtMs)
        assertEquals("unreachable", row.resultCode)
        assertEquals("c1", row.cursorValue)
        assertEquals(2_000, row.updatedAtMs)

        clock.epochMs = 3_000
        pullSource.enqueueFailure(DomainError.Unauthorized())
        assertEquals(SyncResult.Failed, useCase(traceId))
        row = requireRow()
        assertEquals(3_000, row.lastAttemptAtMs)
        assertEquals(1_000, row.lastSuccessAtMs)
        assertEquals("failed", row.resultCode)
        assertEquals(3_000, row.updatedAtMs)

        clock.epochMs = 4_000
        pullSource.enqueueNewInstallation()
        assertEquals(SyncResult.NewSourceInstallation, useCase(traceId))
        row = requireRow()
        assertEquals(4_000, row.lastAttemptAtMs)
        assertEquals(1_000, row.lastSuccessAtMs)
        assertEquals("new_installation", row.resultCode)
        assertEquals("c1", row.cursorValue)
        assertEquals(4_000, row.updatedAtMs)
    }

    @Test
    fun firstEverFailuresWriteAnEmptyCursorRowWithFailedOrUnreachableStatus() = runTest {
        pullSource.enqueueFailure(DomainError.Network(RuntimeException("offline")))
        val useCase = useCase(this)

        assertEquals(SyncResult.Unreachable, useCase(traceId))

        val row = requireRow()
        assertEquals("", row.cursorValue)
        assertNull(row.pinnedSourceId)
        assertEquals(1_000, row.lastAttemptAtMs)
        assertNull(row.lastSuccessAtMs)
        assertEquals("unreachable", row.resultCode)
        assertEquals(1_000, row.updatedAtMs)

        val otherSource = SourceId("other")
        val otherPullSource = FakePullSource<TestCursor>()
        otherPullSource.enqueueFailure(DomainError.Unauthorized())
        val otherUseCase = SyncSourceUseCase(otherSource, otherPullSource, codec, router, cursors, clock, this)
        assertEquals(SyncResult.Failed, otherUseCase(traceId))
        val otherRow = requireNotNull(cursors.find(otherSource))
        assertEquals("", otherRow.cursorValue)
        assertNull(otherRow.pinnedSourceId)
        assertEquals("failed", otherRow.resultCode)
        assertNull(otherRow.lastSuccessAtMs)
    }

    @Test
    fun pageWithNullNextCursorKeepsTheStoredCursorValue() = runTest {
        cursors.seed(
            SyncCursor(
                source = source,
                cursorValue = "c1",
                pinnedSourceId = "install-1",
                lastAttemptAtMs = null,
                lastSuccessAtMs = null,
                resultCode = null,
                updatedAtMs = 10,
            ),
        )
        pullSource.enqueuePage(PullBatch(events = emptyList(), nextCursor = null, hasMore = false))
        val useCase = useCase(this)

        assertEquals(
            SyncResult.Synced(pages = 1, written = 0, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )

        val row = requireRow()
        assertEquals("c1", row.cursorValue)
        assertEquals("install-1", row.pinnedSourceId)
        assertEquals("synced", row.resultCode)
    }

    @Test
    fun nonDomainExceptionsRethrowWithoutRecordingStatus() = runTest {
        pullSource.enqueueFailure(CancellationException("cancelled"))
        val useCase = useCase(this)

        assertFailsWith<CancellationException> { useCase(traceId) }
        assertTrue(cursors.saved.isEmpty())
    }

    private fun useCase(scope: kotlinx.coroutines.CoroutineScope): SyncSourceUseCase<TestCursor> =
        SyncSourceUseCase(source, pullSource, codec, router, cursors, clock, scope)

    private suspend fun requireRow(): SyncCursor = requireNotNull(cursors.find(source))

    private fun page(
        events: List<SourceEvent>,
        next: String,
        hasMore: Boolean,
        skipped: Int = 0,
        pinned: String? = null,
    ): PullBatch<TestCursor> = PullBatch(
        events = events,
        nextCursor = TestCursor(next, pinned),
        hasMore = hasMore,
        skipped = skipped,
    )

    private fun glucose(externalId: String): GlucoseSourceEvent = GlucoseSourceEvent.Active(
        source = source,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        mgDl = 120.0,
    )

    private fun insulin(externalId: String, product: String): InsulinSourceEvent = InsulinSourceEvent.Active(
        source = source,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        units = InsulinUnits(4.0),
        kind = InsulinKind.BOLUS,
        product = product,
    )

    private fun meal(externalId: String): MealSourceEvent = MealSourceEvent.Active(
        source = source,
        externalId = externalId,
        sourceRevision = 1,
        eventTime = eventTime,
        text = "beet soup",
    )

    private data class TestCursor(val after: String, val pinnedSourceId: String?)

    private inner class TestCursorCodec : SyncCursorCodec<TestCursor> {
        val decoded = mutableListOf<Pair<String, String?>>()

        override fun decode(cursorValue: String, pinnedSourceId: String?): TestCursor {
            decoded += cursorValue to pinnedSourceId
            return TestCursor(cursorValue, pinnedSourceId)
        }

        override fun encode(cursor: TestCursor): StoredSyncCursor =
            StoredSyncCursor(cursorValue = cursor.after, pinnedSourceId = cursor.pinnedSourceId)
    }
}
