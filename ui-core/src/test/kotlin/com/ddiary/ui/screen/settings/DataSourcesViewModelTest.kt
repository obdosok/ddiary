package com.ddiary.ui.screen.settings

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.domain.SourceId
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class DataSourcesViewModelTest {
    private val nowMs = 1_700_000_000_000L

    @Test
    fun nullStatusShowsNeverSynced() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        assertEquals(LocalCompanionStatus.NeverSynced, viewModel.state.value.status)
    }

    @Test
    fun syncedStatusShowsConnectedWithLastSuccessTime() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, nowMs - 60_000L, "synced")
        advanceUntilIdle()
        assertEquals(
            LocalCompanionStatus.Connected(nowMs - 60_000L, LocalTime.of(0, 12, 20)),
            viewModel.state.value.status,
        )
    }

    @Test
    fun unreachableStatusWithALastSuccessShowsNotResponding() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, nowMs - 3_600_000L, "unreachable")
        advanceUntilIdle()
        assertEquals(LocalCompanionStatus.NotResponding(nowMs - 3_600_000L), viewModel.state.value.status)
    }

    @Test
    fun failedStatusWithALastSuccessShowsNotResponding() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, nowMs - 3_600_000L, "failed")
        advanceUntilIdle()
        assertEquals(LocalCompanionStatus.NotResponding(nowMs - 3_600_000L), viewModel.state.value.status)
    }

    @Test
    fun unreachableStatusWithoutEverSyncingShowsNeverSynced() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, null, "unreachable")
        advanceUntilIdle()
        assertEquals(LocalCompanionStatus.NeverSynced, viewModel.state.value.status)
    }

    @Test
    fun newInstallationShowsNewInstallationAndOpensTheDialogOnce() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, null, "new_installation")
        advanceUntilIdle()
        assertEquals(LocalCompanionStatus.NewInstallation, viewModel.state.value.status)
        assertTrue(viewModel.state.value.showNewSourceDialog)

        viewModel.onNotNowClicked()
        assertFalse(viewModel.state.value.showNewSourceDialog)
        statuses.value = SyncStatus(nowMs + 1_000L, null, "new_installation")
        advanceUntilIdle()
        assertFalse(viewModel.state.value.showNewSourceDialog)
    }

    @Test
    fun reviewReopensTheDialogAfterNotNow() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, null, "new_installation")
        advanceUntilIdle()
        viewModel.onNotNowClicked()
        viewModel.onReviewClicked()
        assertTrue(viewModel.state.value.showNewSourceDialog)
    }

    @Test
    fun refreshMapsEveryResultToItsSnackbarOrDialog() = runDataSourcesTest {
        val cases = listOf(
            Twin(
                SyncResult.Synced(pages = 1, written = 4, ignored = 0, skipped = 0, unmatchedProduct = 0),
                DataSourcesUiEffect.Synced(4),
            ),
            Twin(
                SyncResult.Synced(pages = 1, written = 0, ignored = 0, skipped = 0, unmatchedProduct = 0),
                DataSourcesUiEffect.UpToDate,
            ),
            Twin(SyncResult.Unreachable, DataSourcesUiEffect.Unreachable),
            Twin(SyncResult.Failed, DataSourcesUiEffect.Failed),
        )
        cases.forEach { (result, effect) ->
            val viewModel = createEffectViewModel(result)
            advanceUntilIdle()
            val effects = mutableListOf<DataSourcesUiEffect>()
            val collector = collectEffects(viewModel, effects)
            advanceUntilIdle()
            viewModel.onRefresh()
            advanceUntilIdle()
            assertEquals(listOf(effect), effects)
            collector.cancel()
        }
    }

    @Test
    fun refreshWithNewSourceInstallationOpensTheDialogAndShowsNoSnackbar() = runDataSourcesTest {
        val viewModel = createEffectViewModel(SyncResult.NewSourceInstallation)
        advanceUntilIdle()
        val effects = mutableListOf<DataSourcesUiEffect>()
        val collector = collectEffects(viewModel, effects)
        advanceUntilIdle()
        viewModel.onRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.showNewSourceDialog)
        assertTrue(effects.isEmpty())
        collector.cancel()
    }

    @Test
    fun refreshCallingTwiceWhileRunningJoinsTheSingleSync() = runDataSourcesTest {
        val gate = CompletableDeferred<SyncResult>()
        val calls = mutableListOf<TraceId>()
        val viewModel = createViewModel(
            statuses = MutableStateFlow(null),
            sync = { traceId ->
                calls += traceId
                gate.await()
            },
        )
        advanceUntilIdle()
        val effects = mutableListOf<DataSourcesUiEffect>()
        val collector = collectEffects(viewModel, effects)
        advanceUntilIdle()

        viewModel.onRefresh()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isSyncing)
        viewModel.onRefresh()
        advanceUntilIdle()
        assertEquals(1, calls.size)
        assertTrue(viewModel.state.value.isSyncing)

        gate.complete(SyncResult.Synced(pages = 1, written = 2, ignored = 0, skipped = 0, unmatchedProduct = 0))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isSyncing)
        assertEquals(listOf<DataSourcesUiEffect>(DataSourcesUiEffect.Synced(2)), effects)
        collector.cancel()
    }

    @Test
    fun notNowClosesTheDialogWithoutConfirmingOrSyncing() = runDataSourcesTest {
        val order = mutableListOf<String>()
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(
            statuses = statuses,
            sync = {
                order += "sync"
                SyncResult.Failed
            },
            confirm = { _, _ -> order += "confirm" },
        )
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, null, "new_installation")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.showNewSourceDialog)

        viewModel.onNotNowClicked()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.showNewSourceDialog)
        assertTrue(order.isEmpty())
    }

    @Test
    fun refreshWhileANewInstallationIsPendingSyncsWithoutConfirming() = runDataSourcesTest {
        val order = mutableListOf<String>()
        val statuses = MutableStateFlow<SyncStatus?>(SyncStatus(nowMs, null, "new_installation"))
        val viewModel = createViewModel(
            statuses = statuses,
            sync = {
                order += "sync"
                SyncResult.NewSourceInstallation
            },
            confirm = { _, _ -> order += "confirm" },
        )
        advanceUntilIdle()

        viewModel.onRefresh()
        advanceUntilIdle()

        assertEquals(listOf("sync"), order)
    }

    @Test
    fun importConfirmsThenSyncsWithTheCompanionSource() = runDataSourcesTest {
        val order = mutableListOf<String>()
        val confirmed = mutableListOf<Pair<SourceId, TraceId>>()
        val synced = mutableListOf<TraceId>()
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(
            statuses = statuses,
            sync = { traceId ->
                order += "sync"
                synced += traceId
                SyncResult.Synced(pages = 1, written = 3, ignored = 0, skipped = 0, unmatchedProduct = 0)
            },
            confirm = { source, traceId ->
                order += "confirm"
                confirmed += source to traceId
            },
        )
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, null, "new_installation")
        advanceUntilIdle()
        val effects = mutableListOf<DataSourcesUiEffect>()
        val collector = collectEffects(viewModel, effects)
        advanceUntilIdle()

        viewModel.onImportClicked()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.showNewSourceDialog)
        assertEquals(listOf("confirm", "sync"), order)
        assertEquals(SourceId.LOCAL_COMPANION, confirmed.single().first)
        assertEquals(1, synced.size)
        assertEquals(listOf<DataSourcesUiEffect>(DataSourcesUiEffect.Synced(3)), effects)
        collector.cancel()
    }

    @Test
    fun importIsIgnoredWhenTheDialogIsNotVisible() = runDataSourcesTest {
        val order = mutableListOf<String>()
        val viewModel = createViewModel(
            statuses = MutableStateFlow(null),
            sync = {
                order += "sync"
                SyncResult.Failed
            },
            confirm = { _, _ -> order += "confirm" },
        )
        advanceUntilIdle()
        viewModel.onImportClicked()
        advanceUntilIdle()
        assertTrue(order.isEmpty())
    }

    @Test
    fun automaticStatusChangeNeverEmitsASnackbar() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        val effects = mutableListOf<DataSourcesUiEffect>()
        val collector = collectEffects(viewModel, effects)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, nowMs, "synced")
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, nowMs, "unreachable")
        advanceUntilIdle()
        assertTrue(effects.isEmpty())
        collector.cancel()
    }

    @Test
    fun statusWithoutAResultCodeButWithALastSuccessShowsConnected() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, nowMs - 120_000L, null)
        advanceUntilIdle()
        assertEquals(
            LocalCompanionStatus.Connected(nowMs - 120_000L, LocalTime.of(0, 11, 20)),
            viewModel.state.value.status,
        )
    }

    @Test
    fun statusWithoutAResultCodeAndWithoutALastSuccessShowsNeverSynced() = runDataSourcesTest {
        val statuses = MutableStateFlow<SyncStatus?>(null)
        val viewModel = createViewModel(statuses)
        advanceUntilIdle()
        statuses.value = SyncStatus(nowMs, null, null)
        advanceUntilIdle()
        assertEquals(LocalCompanionStatus.NeverSynced, viewModel.state.value.status)
    }

    @Test
    fun aThrowingSyncMapsToFailedAndLogsTheFailureOnce() = runDataSourcesTest {
        val idGenerator = FakeIdGenerator()
        val logger = FakeLogger()
        val viewModel = createViewModel(
            statuses = MutableStateFlow(null),
            sync = { error("network crashed") },
            idGenerator = idGenerator,
            logger = logger,
        )
        advanceUntilIdle()
        val effects = mutableListOf<DataSourcesUiEffect>()
        val collector = collectEffects(viewModel, effects)
        advanceUntilIdle()
        viewModel.onRefresh()
        advanceUntilIdle()
        assertEquals(listOf<DataSourcesUiEffect>(DataSourcesUiEffect.Failed), effects)
        assertFalse(viewModel.state.value.isSyncing)
        val record = logger.records.single()
        assertEquals("ui.sync_refresh_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(TraceId(idGenerator.issued.single()), record.traceId)
        assertNotNull(record.error)
        collector.cancel()
    }

    private data class Twin(val result: SyncResult, val effect: DataSourcesUiEffect)

    private fun createEffectViewModel(result: SyncResult): DataSourcesViewModel =
        createViewModel(statuses = MutableStateFlow(null), sync = { result })

    private fun createViewModel(
        statuses: MutableStateFlow<SyncStatus?>,
        sync: suspend (TraceId) -> SyncResult = { SyncResult.Failed },
        confirm: suspend (SourceId, TraceId) -> Unit = { _, _ -> },
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
        logger: FakeLogger = FakeLogger(),
    ): DataSourcesViewModel = DataSourcesViewModel(
        syncLocalCompanion = sync,
        observeSyncStatus = { _: SourceId -> statuses as Flow<SyncStatus?> },
        confirmNewSourceInstallation = confirm,
        idGenerator = idGenerator,
        time = ManualGlucoseTime(
            FakeClock(nowMs),
            DeviceZoneLocalDateTimeConverter(ZoneOffset.ofHours(2)),
        ),
        logger = logger,
    )

    private fun TestScope.collectEffects(
        viewModel: DataSourcesViewModel,
        effects: MutableList<DataSourcesUiEffect>,
    ): Job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        viewModel.effects.collect { effects += it }
    }

    private fun runDataSourcesTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
