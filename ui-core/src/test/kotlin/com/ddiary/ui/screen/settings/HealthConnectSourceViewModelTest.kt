package com.ddiary.ui.screen.settings

import androidx.lifecycle.viewModelScope
import com.ddiary.common.Severity
import com.ddiary.diary.SyncResult
import com.ddiary.diary.SyncStatus
import com.ddiary.domain.SourceId
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class HealthConnectSourceViewModelTest {
    private val nowMs = 1_700_000_000_000L
    private val syncedStatus = SyncStatus(nowMs, nowMs - 300_000L, "synced")

    @Test
    fun theRowStaysHiddenUntilTheFirstCheckFinishes() = runRowTest {
        val viewModel = createViewModel()
        assertEquals(HealthConnectRowState.Checking, viewModel.state.value.row)
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = false), viewModel.state.value.row)
    }

    @Test
    fun notInstalledAndNeedsUpdateAreShownWhateverTheSyncStatus() = runRowTest {
        statuses.value = syncedStatus
        permissions = true
        availability = HealthConnectAvailability.NotInstalled
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.NotInstalled, viewModel.state.value.row)
        availability = HealthConnectAvailability.NeedsUpdate
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.NeedsUpdate, viewModel.state.value.row)
    }

    @Test
    fun missingPermissionsNeverShowConnectedEvenAfterASuccessfulSync() = runRowTest {
        statuses.value = syncedStatus
        permissions = false
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = false), viewModel.state.value.row)
    }

    @Test
    fun grantedPermissionsWithoutASyncShowConnectedNeverSynced() = runRowTest {
        permissions = true
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
    }

    @Test
    fun connectedCarriesTheLastSuccessTime() = runRowTest {
        permissions = true
        statuses.value = syncedStatus
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(nowMs - 300_000L), viewModel.state.value.row)
    }

    @Test
    fun aFailedLastResultShowsFailedWithTheLastSuccess() = runRowTest {
        permissions = true
        statuses.value = SyncStatus(nowMs, nowMs - 300_000L, "failed")
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.Failed(nowMs - 300_000L), viewModel.state.value.row)
    }

    @Test
    fun grantingAfterAllowMovesTheRowToConnected() = runRowTest {
        val viewModel = createViewModel()
        runCurrent()
        permissions = true
        viewModel.onPermissionResult()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
    }

    @Test
    fun aRefusalOffersOpenSettingsAndKeepsItAcrossResumes() = runRowTest {
        val viewModel = createViewModel()
        runCurrent()
        viewModel.onPermissionResult()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = true), viewModel.state.value.row)
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = true), viewModel.state.value.row)
    }

    @Test
    fun grantingInTheSystemSettingsConnectsOnResumeAndForgetsTheRefusal() = runRowTest {
        val viewModel = createViewModel()
        runCurrent()
        viewModel.onPermissionResult()
        runCurrent()
        permissions = true
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
        permissions = false
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = false), viewModel.state.value.row)
    }

    @Test
    fun aMissingSleepPermissionShowsAccessNeededButKeepsRefreshForActivity() = runRowTest {
        permissions = true
        sleepPermission = false
        statuses.value = syncedStatus
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = false, canRefresh = true), viewModel.state.value.row)
        sync = {
            syncCalls++
            SyncResult.Synced(pages = 1, written = 1, ignored = 0, skipped = 0, unmatchedProduct = 0)
        }
        viewModel.onRefresh()
        runCurrent()
        assertEquals(1, syncCalls)
        assertFalse(viewModel.state.value.isSyncing)
    }

    @Test
    fun missingActivityPermissionsStillBlockRefreshWhateverTheSleepState() = runRowTest {
        permissions = false
        sleepPermission = true
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = false), viewModel.state.value.row)
        viewModel.onRefresh()
        runCurrent()
        assertEquals(0, syncCalls)
    }

    @Test
    fun aSleepOnlyRefusalOffersOpenSettingsAndGrantingSleepConnects() = runRowTest {
        permissions = true
        sleepPermission = false
        val viewModel = createViewModel()
        runCurrent()
        viewModel.onPermissionResult()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = true, canRefresh = true), viewModel.state.value.row)
        sleepPermission = true
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
    }

    @Test
    fun anInstallWhileAwayIsPickedUpOnResume() = runRowTest {
        availability = HealthConnectAvailability.NotInstalled
        val viewModel = createViewModel()
        runCurrent()
        availability = HealthConnectAvailability.Installed
        permissions = true
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
    }

    @Test
    fun failedThenRefreshSucceedingShowsConnectedWithTheNewSyncTime() = runRowTest {
        permissions = true
        statuses.value = SyncStatus(nowMs, nowMs - 300_000L, "failed")
        val viewModel = createViewModel()
        runCurrent()
        clock.epochMs = nowMs + 10_000L
        sync = {
            statuses.value = SyncStatus(clock.epochMs, clock.epochMs, "synced")
            SyncResult.Synced(pages = 1, written = 3, ignored = 0, skipped = 0, unmatchedProduct = 0)
        }
        viewModel.onRefresh()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(nowMs + 10_000L), viewModel.state.value.row)
        assertFalse(viewModel.state.value.isSyncing)
    }

    @Test
    fun refreshShowsProgressAndDoesNotStartASecondSyncWhileOneRuns() = runRowTest {
        permissions = true
        val gate = CompletableDeferred<SyncResult>()
        sync = { syncCalls++; gate.await() }
        val viewModel = createViewModel()
        runCurrent()
        viewModel.onRefresh()
        runCurrent()
        assertTrue(viewModel.state.value.isSyncing)
        viewModel.onRefresh()
        runCurrent()
        assertEquals(1, syncCalls)
        gate.complete(SyncResult.Synced(pages = 1, written = 0, ignored = 0, skipped = 0, unmatchedProduct = 0))
        runCurrent()
        assertFalse(viewModel.state.value.isSyncing)
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
    }

    @Test
    fun aFailedOrThrowingRefreshShowsFailedAndLogsTheThrowOnceWithoutHealthData() = runRowTest {
        permissions = true
        val viewModel = createViewModel()
        runCurrent()
        sync = { SyncResult.Unreachable }
        viewModel.onRefresh()
        runCurrent()
        assertEquals(HealthConnectRowState.Failed(null), viewModel.state.value.row)
        sync = { error("boom 72 bpm") }
        viewModel.onRefresh()
        runCurrent()
        assertEquals(HealthConnectRowState.Failed(null), viewModel.state.value.row)
        val record = logger.records.single()
        assertEquals("ui.health_connect_refresh_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertFalse(viewModel.state.value.isSyncing)
    }

    @Test
    fun refreshIsIgnoredWhileTheRowOffersAnotherAction() = runRowTest {
        val viewModel = createViewModel()
        runCurrent()
        viewModel.onRefresh()
        runCurrent()
        assertEquals(0, syncCalls)
        assertFalse(viewModel.state.value.isSyncing)
    }

    @Test
    fun aRefreshThatLostThePermissionMovesTheRowToAccessNeeded() = runRowTest {
        permissions = true
        val viewModel = createViewModel()
        runCurrent()
        sync = { permissions = false; SyncResult.Failed }
        viewModel.onRefresh()
        runCurrent()
        assertEquals(HealthConnectRowState.AccessNeeded(refused = false), viewModel.state.value.row)
    }

    @Test
    fun theAgeClockMovesEveryMinute() = runRowTest {
        permissions = true
        statuses.value = syncedStatus
        val viewModel = createViewModel()
        runCurrent()
        assertEquals(nowMs, viewModel.state.value.nowMs)
        clock.epochMs = nowMs + 60_000L
        advanceTimeBy(59_000L)
        runCurrent()
        assertEquals(nowMs, viewModel.state.value.nowMs)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(nowMs + 60_000L, viewModel.state.value.nowMs)
        clock.epochMs = nowMs + 120_000L
        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(nowMs + 120_000L, viewModel.state.value.nowMs)
    }

    @Test
    fun aFailingAccessCheckKeepsTheLastRowAndLogsIt() = runRowTest {
        permissions = true
        val viewModel = createViewModel()
        runCurrent()
        availabilityFailure = IllegalStateException("provider died")
        viewModel.onResumed()
        runCurrent()
        assertEquals(HealthConnectRowState.Connected(null), viewModel.state.value.row)
        assertEquals("ui.health_connect_check_failed", logger.records.single().eventCode.value)
    }

    private val statuses = MutableStateFlow<SyncStatus?>(null)
    private val clock = FakeClock(nowMs)
    private val logger = FakeLogger()
    private var availability = HealthConnectAvailability.Installed
    private var availabilityFailure: Throwable? = null
    private var permissions = false
    private var sleepPermission = true
    private var syncCalls = 0
    private var sync: suspend () -> SyncResult = { syncCalls++; SyncResult.Failed }

    private val created = mutableListOf<HealthConnectSourceViewModel>()

    private fun createViewModel() = HealthConnectSourceViewModel(
        HealthConnectSourceDependencies(
            availability = { availabilityFailure?.let { throw it }; availability },
            hasPermissions = { permissions },
            hasSleepPermission = { sleepPermission },
            syncHealthConnect = { sync() },
            observeSyncStatus = { source ->
                check(source == SourceId.HEALTH_CONNECT)
                statuses
            },
            idGenerator = FakeIdGenerator(),
            clock = clock,
            logger = logger,
        ),
    ).also { created += it }

    private fun runRowTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            created.forEach { it.viewModelScope.cancel() }
            Dispatchers.resetMain()
        }
    }
}
