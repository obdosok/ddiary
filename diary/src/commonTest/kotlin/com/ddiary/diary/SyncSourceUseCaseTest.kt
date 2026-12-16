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
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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
        ConfirmNewSourceInstallationUseCase(cursors, clock, logger)(source, traceId)

        val confirmed = requireRow()
        assertEquals("", confirmed.cursorValue)
        assertNull(confirmed.pinnedSourceId)
        assertNull(confirmed.resultCode)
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
    fun unavailableSourceReturnsUnreachable() = runTest {
        pullSource.enqueueFailure(DomainError.Unavailable(RuntimeException("503")))
        val useCase = useCase(this)

        assertEquals(SyncResult.Unreachable, useCase(traceId))
        assertEquals("unreachable", requireRow().resultCode)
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
        val otherStore = SyncCursorStore(cursors, clock, logger)
        val otherUseCase = SyncSourceUseCase(otherSource, otherPullSource, codec, router, otherStore, this)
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

    @Test
    fun pageWithHasMoreAndNullNextCursorFailsAndStops() = runTest {
        pullSource.enqueuePage(
            PullBatch(
                events = listOf(glucose("g1")),
                nextCursor = null,
                hasMore = true,
            ),
        )
        val useCase = useCase(this)

        assertEquals(SyncResult.Failed, useCase(traceId))

        val row = requireRow()
        assertEquals("", row.cursorValue)
        assertEquals("failed", row.resultCode)
        assertEquals(1, pullSource.requestedCursors.size)
    }

    @Test
    fun cursorSaveStorageFailureLogsRedactedAndReturnsFailed() = runTest {
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = true))
        pullSource.enqueuePage(page(listOf(glucose("g2")), next = "c2", hasMore = false))
        cursors.saveFailureFor = { row ->
            if (row.cursorValue == "c2") IllegalStateException("disk secret") else null
        }
        val useCase = useCase(this)

        assertEquals(SyncResult.Failed, useCase(traceId))

        val row = requireRow()
        assertEquals("c1", row.cursorValue)
        assertEquals("failed", row.resultCode)
        val record = logger.records.single()
        assertEquals("diary.sync_storage_failed", record.eventCode.value)
        assertEquals(traceId, record.traceId)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
    }

    @Test
    fun cursorFindFailureAndFailedStatusWriteFailureStillReturnFailed() = runTest {
        cursors.findFailure = IllegalStateException("read failed")
        cursors.saveFailureFor = { IllegalStateException("write failed") }
        val useCase = useCase(this)

        assertEquals(SyncResult.Failed, useCase(traceId))

        assertTrue(pullSource.requestedCursors.isEmpty())
        assertEquals(2, logger.records.size)
        assertTrue(
            logger.records.all {
                it.eventCode.value == "diary.sync_storage_failed" && it.traceId == traceId
            },
        )
    }

    @Test
    fun confirmNoExistingRowCreatesCleanEmptyRow() = runTest {
        ConfirmNewSourceInstallationUseCase(cursors, clock, logger)(source, traceId)

        val row = requireRow()
        assertEquals("", row.cursorValue)
        assertNull(row.pinnedSourceId)
        assertNull(row.lastAttemptAtMs)
        assertNull(row.lastSuccessAtMs)
        assertNull(row.resultCode)
        assertEquals(1_000, row.updatedAtMs)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun confirmStorageFailuresLogAndSurfaceStorageDomainError() = runTest {
        val confirm = ConfirmNewSourceInstallationUseCase(cursors, clock, logger)
        cursors.findFailure = IllegalStateException("read failed")
        val findError = assertFailsWith<DomainError.Storage> { confirm(source, traceId) }
        assertTrue(findError.cause is IllegalStateException)
        val record = logger.records.single()
        assertEquals("diary.sync_storage_failed", record.eventCode.value)
        assertEquals(traceId, record.traceId)
        assertEquals("java.lang.IllegalStateException", record.error?.typeName)
        assertTrue(cursors.saved.isEmpty())

        cursors.findFailure = null
        cursors.saveFailureFor = { IllegalStateException("write failed") }
        val saveError = assertFailsWith<DomainError.Storage> { confirm(source, traceId) }
        assertTrue(saveError.cause is IllegalStateException)
        assertEquals(2, logger.records.size)
        assertEquals("diary.sync_storage_failed", logger.records.last().eventCode.value)
    }

    @Test
    fun nonDomainPullFailurePropagatesAndNextCallStartsFreshSync() = runTest {
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val useCase = useCase(scope)
        pullSource.enqueueFailure(IllegalStateException("boom"))

        assertFailsWith<IllegalStateException> { useCase(traceId) }

        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = false))
        assertEquals(
            SyncResult.Synced(pages = 1, written = 1, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )
        assertEquals(listOf<TestCursor?>(null, null), pullSource.requestedCursors)
        assertTrue(logger.records.isEmpty())
        scope.cancel()
    }

    @Test
    fun cancelledBeforeStartJobDoesNotBlockLaterCalls() = runTest {
        val scope = CoroutineScope(
            coroutineContext + CancelFirstDispatchDispatcher(StandardTestDispatcher(testScheduler)),
        )
        val useCase = useCase(scope)
        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = false))

        assertFailsWith<CancellationException> { useCase(traceId) }
        assertTrue(pullSource.requestedCursors.isEmpty())
        assertTrue(cursors.saved.isEmpty())

        pullSource.enqueuePage(page(listOf(glucose("g1")), next = "c1", hasMore = false))
        assertEquals(
            SyncResult.Synced(pages = 1, written = 1, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )
        assertEquals(listOf<TestCursor?>(null), pullSource.requestedCursors)
        assertEquals("c1", requireRow().cursorValue)
    }

    @Test
    fun replayAfterCursorSaveFailureMatchesCleanSync() = runTest {
        val pageOne = page(
            events = listOf(
                glucose("g1"),
                glucose("g2"),
                insulin("i1", product = "Fiasp"),
                meal("m1"),
            ),
            next = "c1",
            hasMore = true,
        )
        val pageTwo = page(
            events = listOf(
                deletedGlucose("g1", revision = 2),
                glucose("g3"),
                deletedMeal("m1", revision = 2),
                meal("m2"),
            ),
            next = "c2",
            hasMore = false,
        )
        pullSource.enqueuePage(pageOne)
        var failedOnce = false
        cursors.saveFailureFor = { row ->
            if (!failedOnce && row.cursorValue == "c1") {
                failedOnce = true
                IllegalStateException("disk full")
            } else {
                null
            }
        }
        val useCase = useCase(this)

        assertEquals(SyncResult.Failed, useCase(traceId))
        assertEquals("", requireRow().cursorValue)

        val userDeleted = glucoseRepository.observeReadings().first().single { it.externalId == "g2" }
        glucoseRepository.softDelete(userDeleted.id, deletedAtMs = 1_500)

        pullSource.enqueuePage(pageOne)
        pullSource.enqueuePage(pageTwo)
        assertEquals(
            SyncResult.Synced(pages = 2, written = 4, ignored = 4, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )
        assertEquals("c2", requireRow().cursorValue)
        assertEquals("synced", requireRow().resultCode)

        val clean = runCleanSync(pageOne, pageTwo, this)
        assertEquals(
            snapshotOf(clean.glucose, clean.insulin, clean.meal, clean.cursors),
            snapshotOf(glucoseRepository, insulinRepository, mealRepository, cursors),
        )
        assertEquals(listOf("g3"), glucoseRepository.observeReadings().first().map { it.externalId })
        assertTrue(mealRepository.activeMeals.none { it.externalId == "m1" })
    }

    private fun useCase(scope: CoroutineScope): SyncSourceUseCase<TestCursor> =
        SyncSourceUseCase(
            source,
            pullSource,
            codec,
            router,
            SyncCursorStore(cursors, clock, logger),
            scope,
        )

    private suspend fun runCleanSync(
        pageOne: PullBatch<TestCursor>,
        pageTwo: PullBatch<TestCursor>,
        scope: CoroutineScope,
    ): CleanFakes {
        val clean = CleanFakes()
        val pull = FakePullSource<TestCursor>()
        pull.enqueuePage(pageOne)
        pull.enqueuePage(pageTwo)
        val useCase = SyncSourceUseCase(
            source = source,
            pullSource = pull,
            codec = codec,
            router = routerFor(clean),
            store = SyncCursorStore(clean.cursors, clock, clean.logger),
            scope = scope,
        )
        assertEquals(
            SyncResult.Synced(pages = 2, written = 8, ignored = 0, skipped = 0, unmatchedProduct = 0),
            useCase(traceId),
        )
        val userDeleted = clean.glucose.observeReadings().first().single { it.externalId == "g2" }
        clean.glucose.softDelete(userDeleted.id, deletedAtMs = 1_500)
        return clean
    }

    private fun routerFor(clean: CleanFakes): IngestionRouter = IngestionRouter(
        glucose = GlucoseEntryService(clean.glucose, clock, clean.ids, clean.logger),
        insulin = InsulinEntryService(
            repository = clean.insulin,
            catalogRepository = catalogRepository,
            resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, clean.insulin),
            clock = clock,
            idGenerator = clean.ids,
            logger = clean.logger,
        ),
        meal = MealEntryService(clean.meal, clock, clean.ids, clean.logger),
    )

    private data class RepositorySnapshot(
        val readings: List<GlucoseReading>,
        val auditReadings: List<GlucoseReading>,
        val deletedCount: Int,
        val userDeletedCount: Int,
        val doses: List<InsulinRecord>,
        val meals: List<MealReading>,
        val cursorValue: String?,
        val resultCode: String?,
    )

    private suspend fun snapshotOf(
        glucose: FakeGlucoseRepository,
        insulin: FakeInsulinRepository,
        meal: FakeMealRepository,
        syncCursors: FakeSyncCursorRepository,
    ): RepositorySnapshot {
        val row = syncCursors.find(source)
        val readings = glucose.observeReadings().first()
        val auditReadings = glucose.observeAuditReadings().first()
        val doses = insulin.observeVisibleDoses().first()
        return RepositorySnapshot(
            readings = readings.map { it.copy(id = "") },
            auditReadings = auditReadings.map { it.copy(id = "") },
            deletedCount = glucose.deletedIds.size,
            userDeletedCount = glucose.userDeletedIds.size,
            doses = doses.map { it.copy(id = "") },
            meals = meal.activeMeals.map { it.copy(id = "") },
            cursorValue = row?.cursorValue,
            resultCode = row?.resultCode,
        )
    }

    private class CleanFakes {
        val glucose = FakeGlucoseRepository()
        val insulin = FakeInsulinRepository()
        val meal = FakeMealRepository()
        val logger = FakeLogger()
        val ids = SequentialIdGenerator()
        val cursors = FakeSyncCursorRepository()
    }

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

    private fun deletedGlucose(externalId: String, revision: Long): GlucoseSourceEvent =
        GlucoseSourceEvent.Deleted(
            source = source,
            externalId = externalId,
            sourceRevision = revision,
            eventTime = eventTime,
        )

    private fun deletedMeal(externalId: String, revision: Long): MealSourceEvent =
        MealSourceEvent.Deleted(
            source = source,
            externalId = externalId,
            sourceRevision = revision,
            eventTime = eventTime,
        )

    private class CancelFirstDispatchDispatcher(
        private val delegate: CoroutineDispatcher,
    ) : CoroutineDispatcher() {
        private var cancelledFirst = false

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (!cancelledFirst) {
                cancelledFirst = true
                context[Job]?.cancel()
            }
            delegate.dispatch(context, block)
        }
    }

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
