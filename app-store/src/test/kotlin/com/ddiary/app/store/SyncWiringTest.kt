package com.ddiary.app.store

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.diary.ActivityImportWrite
import com.ddiary.diary.ActivityImportWriteResult
import com.ddiary.diary.ActivityRepository
import com.ddiary.diary.MealRepository
import com.ddiary.diary.SleepImportWrite
import com.ddiary.diary.SleepImportWriteResult
import com.ddiary.diary.SleepRepository
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncCursor
import com.ddiary.diary.SyncCursorRepository
import com.ddiary.domain.DomainError
import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.PullSource
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.sleep.SleepSession
import com.ddiary.ingest.healthconnect.HcChanges
import com.ddiary.ingest.healthconnect.HcHeartRateRecord
import com.ddiary.ingest.healthconnect.HcHeartRateSample
import com.ddiary.ingest.healthconnect.HcRecordType
import com.ddiary.ingest.healthconnect.HcSession
import com.ddiary.ingest.healthconnect.HcSleepSession
import com.ddiary.ingest.healthconnect.HcStepsMinute
import com.ddiary.ingest.healthconnect.HealthConnectActivityCursor
import com.ddiary.ingest.healthconnect.HealthConnectActivitySource
import com.ddiary.ingest.healthconnect.HealthConnectCursorCodec
import com.ddiary.ingest.healthconnect.HealthConnectPermissionException
import com.ddiary.ingest.healthconnect.HealthConnectReader
import com.ddiary.ingest.healthconnect.HealthConnectSleepCursor
import com.ddiary.ingest.healthconnect.HealthConnectSleepCursorCodec
import com.ddiary.ingest.healthconnect.HealthConnectSleepSource
import com.ddiary.ingest.localevents.LocalEventsCursor
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.screen.composer.ComposerRepositories
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

class SyncWiringTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val activityRepository = RecordingActivityRepository()
    private val sleepRepository = RecordingSleepRepository()
    private val cursors = InMemorySyncCursorRepository()
    private val logging = LoggingComponents(
        logger = object : Logger {
            override fun log(record: LogRecord) = Unit
        },
        clock = object : Clock {
            override fun nowUtcEpochMs(): Long = NOW_MS

            override fun currentUtcOffsetSeconds(): Int = 0
        },
        idGenerator = object : IdGenerator {
            private var next = 0

            override fun nextId(): String = "id-${next++}"
        },
    )
    private val router = buildIngestionRouter(
        repositories = ComposerRepositories(unused(), unused(), unused(), unused(), unused()),
        mealRepository = unused<MealRepository>(),
        activityRepository = activityRepository,
        sleepRepository = sleepRepository,
        logging = logging,
    )

    @Test
    fun foregroundTriggerSyncsHealthConnectSamplesAndSessionsIntoTheActivityRepository() {
        val companion = CountingLocalSource()
        val wiring = wiring(companion, healthConnectSource())

        wiring.foregroundTrigger.onActivityStarted()

        val writes = activityRepository.writes
        assertTrue(writes.any { it is ActivityImportWrite.Sample && it.sample.source == SourceId.HEALTH_CONNECT })
        assertEquals(
            listOf("session-1"),
            writes.filterIsInstance<ActivityImportWrite.Session>().map { it.session.externalId },
        )
        assertEquals(1, companion.fetches)
        val stored = runBlocking { cursors.find(SourceId.HEALTH_CONNECT) }
        assertTrue(stored != null && stored.cursorValue.startsWith("t."), "Got: $stored")
        scope.cancel()
    }

    @Test
    fun aFailingCompanionSourceDoesNotStopHealthConnect() {
        val failing = object : PullSource<LocalEventsCursor> {
            override suspend fun fetchSince(cursor: LocalEventsCursor?): PullResult<LocalEventsCursor> =
                throw DomainError.Unavailable(IllegalStateException("down"))
        }
        val wiring = wiring(failing, healthConnectSource())

        wiring.foregroundTrigger.onActivityStarted()

        assertTrue(activityRepository.writes.isNotEmpty())
        scope.cancel()
    }

    @Test
    fun aHangingHealthConnectSourceDoesNotStopTheCompanionSync() {
        val hanging = object : PullSource<HealthConnectActivityCursor> {
            override suspend fun fetchSince(
                cursor: HealthConnectActivityCursor?,
            ): PullResult<HealthConnectActivityCursor> =
                awaitCancellation()
        }
        val companion = CountingLocalSource()
        val wiring = wiring(companion, hanging)

        wiring.foregroundTrigger.onActivityStarted()

        assertEquals(1, companion.fetches)
        scope.cancel()
    }

    @Test
    fun aFailingHealthConnectSourceDoesNotStopTheCompanionSync() {
        val failing = object : PullSource<HealthConnectActivityCursor> {
            override suspend fun fetchSince(
                cursor: HealthConnectActivityCursor?,
            ): PullResult<HealthConnectActivityCursor> =
                throw DomainError.Unauthorized()
        }
        val companion = CountingLocalSource()
        val wiring = wiring(companion, failing)

        wiring.foregroundTrigger.onActivityStarted()

        assertEquals(1, companion.fetches)
        scope.cancel()
    }

    @Test
    fun foregroundTriggerSyncsSleepThroughTheRouterIntoTheSleepRepository() {
        val wiring = wiring(CountingLocalSource(), healthConnectSource())

        wiring.foregroundTrigger.onActivityStarted()

        val sessions = sleepRepository.writes.filterIsInstance<SleepImportWrite.Session>()
        assertEquals(listOf("sleep-1"), sessions.map { it.session.externalId })
        assertEquals(SourceId.HEALTH_CONNECT, sessions.single().session.source)
        scope.cancel()
    }

    @Test
    fun theTwoHealthConnectSourcesPersistTheirCursorsAndStatusesIndependently() {
        val wiring = wiring(CountingLocalSource(), healthConnectSource())

        wiring.foregroundTrigger.onActivityStarted()

        val activityRow = requireNotNull(runBlocking { cursors.find(SourceId.HEALTH_CONNECT) })
        val sleepRow = requireNotNull(runBlocking { cursors.find(HealthConnectSleepSource.SYNC_KEY) })
        assertTrue(HealthConnectCursorCodec.decode(activityRow.cursorValue) is HealthConnectActivityCursor.Tracking)
        assertEquals(
            HealthConnectSleepCursor.Tracking("token-SLEEP"),
            HealthConnectSleepCursorCodec.decode(sleepRow.cursorValue),
        )
        assertEquals("synced", activityRow.resultCode)
        assertEquals("synced", sleepRow.resultCode)
        scope.cancel()
    }

    @Test
    fun aMissingSleepPermissionLeavesTheActivitySyncAndItsStatusUntouched() {
        val reader = FakeReader(sleepDenied = true)
        val wiring = wiring(CountingLocalSource(), healthConnectSource(reader), reader)

        wiring.foregroundTrigger.onActivityStarted()

        assertTrue(activityRepository.writes.isNotEmpty())
        assertTrue(sleepRepository.writes.isEmpty())
        assertEquals("synced", runBlocking { cursors.find(SourceId.HEALTH_CONNECT) }?.resultCode)
        assertEquals("failed", runBlocking { cursors.find(HealthConnectSleepSource.SYNC_KEY) }?.resultCode)
        scope.cancel()
    }

    @Test
    fun refreshSyncsActivityAndSleepAndReturnsTheActivityResult() {
        val allowed = wiring(CountingLocalSource(), healthConnectSource())
        val result = runBlocking { allowed.components.refreshHealthConnect(TraceId("refresh-1")) }
        assertTrue(result is SyncResult.Synced, "Got: $result")
        assertEquals(1, sleepRepository.writes.size)
        scope.cancel()
    }

    @Test
    fun refreshStaysSyncedForActivityWhenTheSleepPermissionIsMissing() {
        val reader = FakeReader(sleepDenied = true)
        val wiring = wiring(CountingLocalSource(), healthConnectSource(reader), reader)

        val result = runBlocking { wiring.components.refreshHealthConnect(TraceId("refresh-2")) }

        assertTrue(result is SyncResult.Synced, "Got: $result")
        assertTrue(activityRepository.writes.isNotEmpty())
        assertTrue(sleepRepository.writes.isEmpty())
        scope.cancel()
    }

    private fun wiring(
        local: PullSource<LocalEventsCursor>,
        healthConnect: PullSource<HealthConnectActivityCursor>,
        reader: FakeReader = FakeReader(),
    ) = buildSyncWiring(
        router,
        cursors,
        SyncSources(local, healthConnect, HealthConnectSleepSource(reader, nowMs = { NOW_MS })),
        logging,
        scope,
    )

    private fun healthConnectSource(reader: FakeReader = FakeReader()) =
        HealthConnectActivitySource(reader, nowMs = { NOW_MS })

    private class CountingLocalSource : PullSource<LocalEventsCursor> {
        var fetches = 0

        override suspend fun fetchSince(cursor: LocalEventsCursor?): PullResult<LocalEventsCursor> {
            fetches++
            return PullResult.Page(PullBatch(emptyList(), LocalEventsCursor(after = 1L, pinnedSourceId = "s"), false))
        }
    }

    private class FakeReader(private val sleepDenied: Boolean = false) : HealthConnectReader {
        override suspend fun checkAccess() = Unit

        override suspend fun checkSleepAccess() {
            if (sleepDenied) throw HealthConnectPermissionException()
        }

        override suspend fun readSleepSessions(startMs: Long, endMs: Long): List<HcSleepSession> =
            listOf(HcSleepSession("sleep-1", SLEEP_START_MS, 0, SLEEP_START_MS + 18_000_000L, emptyList()))
                .filter { it.endMs > startMs && it.startMs < endMs }

        override suspend fun readHeartRate(startMs: Long, endMs: Long): List<HcHeartRateRecord> =
            listOf(HcHeartRateRecord("origin", 0, listOf(HcHeartRateSample(HR_AT_MS, 70L))))
                .filter { HR_AT_MS in startMs until endMs }

        override suspend fun readStepMinutes(startMs: Long, endMs: Long): List<HcStepsMinute> =
            listOf(HcStepsMinute(STEPS_AT_MS, 0, 40L)).filter { it.startMs in startMs until endMs }

        override suspend fun readSessions(startMs: Long, endMs: Long): List<HcSession> =
            listOf(HcSession("session-1", SESSION_START_MS, 0, SESSION_START_MS + 1_800_000L, 0, null, null))
                .filter { it.endMs > startMs && it.startMs < endMs }

        override suspend fun changesToken(type: HcRecordType): String = "token-${type.name}"

        override suspend fun changes(token: String): HcChanges = HcChanges(nextToken = token, hasMore = false)
    }

    private class RecordingActivityRepository : ActivityRepository {
        val writes = mutableListOf<ActivityImportWrite>()

        override suspend fun importBatch(writes: List<ActivityImportWrite>): ActivityImportWriteResult {
            this.writes += writes
            return ActivityImportWriteResult(written = writes.size, ignored = 0)
        }

        override suspend fun saveSession(session: ActivitySession, updatedAtMs: Long) = error("unused")

        override suspend fun findActiveById(id: String): ActivitySession? = error("unused")

        override suspend fun updateSession(session: ActivitySession, updatedAtMs: Long) = error("unused")

        override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = error("unused")

        override suspend fun restoreSession(id: String): Boolean = error("unused")

        override fun observeSamples(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySample>> = error("unused")

        override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<ActivitySession>> = error("unused")
    }

    private class RecordingSleepRepository : SleepRepository {
        val writes = mutableListOf<SleepImportWrite>()

        override suspend fun importBatch(writes: List<SleepImportWrite>): SleepImportWriteResult {
            this.writes += writes
            return SleepImportWriteResult(written = writes.size, ignored = 0)
        }

        override suspend fun deleteSession(id: String, deletedAtMs: Long): Boolean = error("unused")

        override fun observeSessions(fromUtcMs: Long, toUtcMs: Long): Flow<List<SleepSession>> = error("unused")
    }

    private class InMemorySyncCursorRepository : SyncCursorRepository {
        private val rows = MutableStateFlow<Map<SourceId, SyncCursor>>(emptyMap())

        override fun observeCursor(source: SourceId): Flow<SyncCursor?> = rows.map { it[source] }

        override suspend fun find(source: SourceId): SyncCursor? = rows.value[source]

        override suspend fun save(cursor: SyncCursor) {
            rows.value = rows.value + (cursor.source to cursor)
        }
    }

    private companion object {
        const val NOW_MS = 1_800_000_000_000L
        const val HR_AT_MS = NOW_MS - 10_800_000L
        const val STEPS_AT_MS = NOW_MS - 7_200_000L
        const val SESSION_START_MS = NOW_MS - 3_600_000L
        const val SLEEP_START_MS = NOW_MS - 21_600_000L

        /** A repository the test never reaches: any call fails loudly. */
        inline fun <reified T : Any> unused(): T = Proxy.newProxyInstance(
            T::class.java.classLoader,
            arrayOf(T::class.java),
        ) { _, method, _ -> error("unexpected call to ${method.name}") } as T
    }
}
