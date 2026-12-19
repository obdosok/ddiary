package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BleSessionMachineTest {
    private val clock = TestClock()
    private val machine = BleSessionMachine(clock, PacketAssembler(clock))

    private fun send(event: BleEvent): List<BleCommand> = machine.onEvent(event)

    private fun start(index: Int = 5, limit: Int = 2_000) = send(BleEvent.Start(index, limit))

    private fun fire(timer: BleTimer) = send(BleEvent.TimerFired(timer))

    private fun upToNotifications() {
        send(BleEvent.Connected)
        send(BleEvent.ServicesDiscovered)
        send(BleEvent.LoginWritten(true))
        send(BleEvent.NotificationsEnabled(true))
    }

    private fun deliver(seed: Int): List<BleCommand> {
        val p = ByteArray(46) { (it + seed).toByte() }
        send(BleEvent.FragmentReceived(p.copyOfRange(0, 20)))
        send(BleEvent.FragmentReceived(p.copyOfRange(20, 38)))
        return send(BleEvent.FragmentReceived(p.copyOfRange(38, 46)))
    }

    private fun statuses(commands: List<BleCommand>) =
        commands.filterIsInstance<BleCommand.PublishStatus>().map { it.status }

    private fun backoffDelay(commands: List<BleCommand>) =
        commands.filterIsInstance<BleCommand.ScheduleTimer>().single { it.timer == BleTimer.Backoff }.delayMs

    @Test
    fun startConnectsDirectWithWakeLockAndWatchdog() {
        val out = start()
        assertEquals(
            listOf(
                BleCommand.ScheduleTimer(BleTimer.Watchdog, 20_000),
                BleCommand.AcquireWakeLock,
                BleCommand.ScheduleTimer(BleTimer.WakeLock, 60_000),
                BleCommand.ConnectDirect,
                BleCommand.PublishStatus(LinkStatus.Connecting, null),
            ),
            out,
        )
    }

    @Test
    fun secondStartIsIgnored() {
        start()
        assertEquals(emptyList(), start())
    }

    @Test
    fun loginIsWrittenAtOnceOnServicesDiscovered() {
        start()
        assertEquals(emptyList(), send(BleEvent.Connected))
        assertEquals(listOf(BleCommand.WriteLogin(5)), send(BleEvent.ServicesDiscovered))
    }

    @Test
    fun notificationsFollowTheLoginWrite() {
        start()
        send(BleEvent.Connected)
        send(BleEvent.ServicesDiscovered)
        assertEquals(listOf(BleCommand.EnableNotifications), send(BleEvent.LoginWritten(true)))
        assertEquals(emptyList(), send(BleEvent.NotificationsEnabled(true)))
    }

    private fun runsLoginBeforeNotifications(sequence: List<BleEvent>): Boolean {
        val m = BleSessionMachine(clock, PacketAssembler(clock))
        m.onEvent(BleEvent.Start(1, 2_000))
        var loggedIn = false
        for (e in sequence) {
            val cmds = m.onEvent(e)
            if (cmds.any { it is BleCommand.WriteLogin }) loggedIn = true
            val enables = BleCommand.EnableNotifications in cmds
            if (enables && (!loggedIn || e !is BleEvent.LoginWritten)) return false
            if (BleCommand.Close in cmds) loggedIn = false
        }
        return true
    }

    @Test
    fun notificationsAreNeverEnabledBeforeTheLoginWrite() {
        val events = listOf(
            BleEvent.Connected, BleEvent.ServicesDiscovered, BleEvent.LoginWritten(true),
            BleEvent.LoginWritten(false), BleEvent.NotificationsEnabled(true), BleEvent.Disconnected,
            BleEvent.TimerFired(BleTimer.Backoff), BleEvent.TimerFired(BleTimer.Watchdog),
            BleEvent.TimerFired(BleTimer.ForceClose),
        )
        val sequences = events.flatMap { a -> events.flatMap { b -> events.map { c -> listOf(a, b, c) } } }
        assertTrue(sequences.all { runsLoginBeforeNotifications(it) })
    }

    @Test
    fun servicesBeforeConnectedAreIgnored() {
        start()
        assertEquals(emptyList(), send(BleEvent.ServicesDiscovered))
        assertEquals(emptyList(), send(BleEvent.LoginWritten(true)))
        assertEquals(emptyList(), send(BleEvent.NotificationsEnabled(true)))
    }

    @Test
    fun failedLoginWriteDisconnectsWithForceCloseTimer() {
        start()
        send(BleEvent.Connected)
        send(BleEvent.ServicesDiscovered)
        assertEquals(
            listOf(BleCommand.Disconnect, BleCommand.ScheduleTimer(BleTimer.ForceClose, 5_000)),
            send(BleEvent.LoginWritten(false)),
        )
    }

    @Test
    fun failedNotificationEnableDisconnects() {
        start()
        send(BleEvent.Connected)
        send(BleEvent.ServicesDiscovered)
        send(BleEvent.LoginWritten(true))
        assertEquals(BleCommand.Disconnect, send(BleEvent.NotificationsEnabled(false)).first())
    }

    @Test
    fun firstFullPacketAdvancesIndexPersistsAndDelivers() {
        start(index = 5)
        upToNotifications()
        assertEquals(5, machine.nextConnectionIndex)
        val out = deliver(1)
        assertEquals(6, machine.nextConnectionIndex)
        assertTrue(BleCommand.PersistConnectionIndex(6) in out)
        assertTrue(BleCommand.ReleaseWakeLock in out)
        assertEquals(1, out.filterIsInstance<BleCommand.DeliverPacket>().size)
        assertEquals(listOf(LinkStatus.Streaming), statuses(out))
        assertEquals(clock.nowMs, out.filterIsInstance<BleCommand.PublishStatus>().single().lastPacketTimeUtcMs)
    }

    @Test
    fun partialFragmentsDoNotAdvanceTheIndex() {
        start(index = 5)
        upToNotifications()
        send(BleEvent.FragmentReceived(ByteArray(20)))
        send(BleEvent.FragmentReceived(ByteArray(18)))
        assertEquals(5, machine.nextConnectionIndex)
    }

    @Test
    fun indexAdvancesOnlyOncePerSessionAndDuplicatesAreNotDelivered() {
        start(index = 5)
        upToNotifications()
        deliver(1)
        val dup = deliver(1)
        assertFalse(dup.any { it is BleCommand.DeliverPacket })
        val next = deliver(2)
        assertEquals(1, next.filterIsInstance<BleCommand.DeliverPacket>().size)
        assertEquals(6, machine.nextConnectionIndex)
        assertFalse(next.any { it is BleCommand.PersistConnectionIndex })
    }

    @Test
    fun aLoginWithoutAPacketKeepsTheStoredIndexAndProbesTheNextOneSoon() {
        start(index = 5)
        upToNotifications()
        val drop = send(BleEvent.Disconnected)
        assertEquals(5, machine.nextConnectionIndex)
        assertEquals(BleSessionMachine.BACKOFF_MS.first(), backoffDelay(drop))
        fire(BleTimer.Backoff)
        send(BleEvent.Connected)
        assertEquals(6, machine.nextLoginIndex)
        assertEquals(listOf(BleCommand.WriteLogin(6)), send(BleEvent.ServicesDiscovered))
    }

    @Test
    fun theProbeWalksPastTheStoredIndexThenBelowItAndAPacketStoresTheProbedIndexPlusOne() {
        start(index = 5)
        val probed = (1..9).map {
            send(BleEvent.Connected)
            val login = send(BleEvent.ServicesDiscovered).filterIsInstance<BleCommand.WriteLogin>().single()
            send(BleEvent.Disconnected)
            fire(BleTimer.Backoff)
            login.connectionIndex
        }
        assertEquals(listOf(5, 6, 7, 8, 9, 10, 11, 12, 13), probed)
        send(BleEvent.Connected)
        assertEquals(listOf(BleCommand.WriteLogin(4)), send(BleEvent.ServicesDiscovered))
        send(BleEvent.LoginWritten(true))
        send(BleEvent.NotificationsEnabled(true))
        val first = deliver(1)
        assertTrue(BleCommand.PersistConnectionIndex(5) in first)
        assertEquals(5, machine.nextLoginIndex)
    }

    @Test
    fun aDropBeforeTheLoginDoesNotMoveTheProbe() {
        start(index = 5)
        send(BleEvent.Connected)
        send(BleEvent.Disconnected)
        fire(BleTimer.Backoff)
        send(BleEvent.Connected)
        assertEquals(listOf(BleCommand.WriteLogin(5)), send(BleEvent.ServicesDiscovered))
    }

    @Test
    fun nextSessionAfterAProductiveOneUsesTheAdvancedIndex() {
        start(index = 5)
        upToNotifications()
        deliver(1)
        send(BleEvent.Disconnected)
        fire(BleTimer.Backoff)
        send(BleEvent.Connected)
        assertEquals(listOf(BleCommand.WriteLogin(6)), send(BleEvent.ServicesDiscovered))
    }

    @Test
    fun disconnectDropsToBackoffClosesAndPublishesWaiting() {
        start()
        val out = send(BleEvent.Disconnected)
        assertTrue(BleCommand.Close in out)
        assertTrue(BleCommand.ReleaseWakeLock in out)
        assertEquals(15_000, backoffDelay(out))
        assertEquals(listOf(LinkStatus.Waiting), statuses(out))
    }

    @Test
    fun productiveDropPublishesLostWithLastPacketTime() {
        start()
        upToNotifications()
        deliver(1)
        val out = send(BleEvent.Disconnected)
        val published = out.filterIsInstance<BleCommand.PublishStatus>()
        assertEquals(listOf(BleCommand.PublishStatus(LinkStatus.Lost, clock.nowMs)), published)
    }

    @Test
    fun backoffLadderGrowsAndCapsAtFiveMinutes() {
        start()
        val delays = mutableListOf<Long>()
        repeat(7) {
            delays += backoffDelay(send(BleEvent.Disconnected))
            fire(BleTimer.Backoff)
        }
        assertEquals(listOf(15_000L, 30_000, 60_000, 120_000, 300_000, 300_000, 300_000), delays)
    }

    @Test
    fun backoffResetsAfterAProductiveSession() {
        start()
        repeat(3) {
            send(BleEvent.Disconnected)
            fire(BleTimer.Backoff)
        }
        upToNotifications()
        deliver(1)
        assertEquals(15_000, backoffDelay(send(BleEvent.Disconnected)))
        fire(BleTimer.Backoff)
        assertEquals(30_000, backoffDelay(send(BleEvent.Disconnected)))
    }

    @Test
    fun backoffTimerStartsADirectConnect() {
        start()
        send(BleEvent.Disconnected)
        val out = fire(BleTimer.Backoff)
        assertTrue(BleCommand.ConnectDirect in out)
        assertEquals(listOf(LinkStatus.Connecting), statuses(out))
    }

    @Test
    fun staleBackoffTimerIsIgnoredWhileConnecting() {
        start()
        assertEquals(emptyList(), fire(BleTimer.Backoff))
    }

    @Test
    fun watchdogReschedulesEveryTwentySeconds() {
        start()
        clock.nowMs += 20_000
        assertTrue(BleCommand.ScheduleTimer(BleTimer.Watchdog, 20_000) in fire(BleTimer.Watchdog))
    }

    @Test
    fun directConnectWithoutPacketFor45sFallsBackToAutoConnect() {
        start()
        clock.nowMs += 44_999
        assertFalse(BleCommand.ConnectAutoConnect in fire(BleTimer.Watchdog))
        clock.nowMs += 1
        val out = fire(BleTimer.Watchdog)
        assertTrue(BleCommand.Close in out)
        assertTrue(BleCommand.ConnectAutoConnect in out)
        assertTrue(BleCommand.ReleaseWakeLock in out)
        assertEquals(listOf(LinkStatus.Waiting), statuses(out))
    }

    @Test
    fun connectedWithoutPacketFor45sForcesDisconnect() {
        start()
        send(BleEvent.Connected)
        clock.nowMs += 45_000
        val out = fire(BleTimer.Watchdog)
        assertTrue(BleCommand.Disconnect in out)
        assertTrue(BleCommand.ScheduleTimer(BleTimer.ForceClose, 5_000) in out)
    }

    @Test
    fun silentLiveSessionForcesReconnectAfter150s() {
        start()
        upToNotifications()
        deliver(1)
        clock.nowMs += 149_999
        assertFalse(BleCommand.Disconnect in fire(BleTimer.Watchdog))
        clock.nowMs += 1
        assertTrue(BleCommand.Disconnect in fire(BleTimer.Watchdog))
    }

    @Test
    fun duplicatePacketKeepsTheLiveSessionAlive() {
        start()
        upToNotifications()
        deliver(1)
        clock.nowMs += 100_000
        deliver(1)
        clock.nowMs += 100_000
        assertFalse(BleCommand.Disconnect in fire(BleTimer.Watchdog))
    }

    @Test
    fun forceCloseAfterFiveSecondsClosesAndBacksOff() {
        start()
        send(BleEvent.Connected)
        clock.nowMs += 45_000
        fire(BleTimer.Watchdog)
        val out = fire(BleTimer.ForceClose)
        assertTrue(BleCommand.Close in out)
        assertEquals(15_000, backoffDelay(out))
    }

    @Test
    fun disconnectCallbackAfterForcedDisconnectCancelsForceClose() {
        start()
        send(BleEvent.Connected)
        clock.nowMs += 45_000
        fire(BleTimer.Watchdog)
        val out = send(BleEvent.Disconnected)
        assertTrue(BleCommand.CancelTimer(BleTimer.ForceClose) in out)
        assertEquals(emptyList(), fire(BleTimer.ForceClose))
    }

    @Test
    fun autoConnectWaitIsRecycledAfterTenMinutes() {
        start()
        clock.nowMs += 45_000
        fire(BleTimer.Watchdog)
        clock.nowMs += 599_999
        assertFalse(BleCommand.ConnectAutoConnect in fire(BleTimer.Watchdog))
        clock.nowMs += 1
        val out = fire(BleTimer.Watchdog)
        assertTrue(BleCommand.Close in out)
        assertTrue(BleCommand.ConnectAutoConnect in out)
    }

    @Test
    fun autoConnectedSensorRunsTheFullLoginSequenceAgain() {
        start(index = 7)
        clock.nowMs += 45_000
        fire(BleTimer.Watchdog)
        clock.nowMs += 100_000
        val connected = send(BleEvent.Connected)
        assertTrue(BleCommand.AcquireWakeLock in connected)
        assertEquals(listOf(LinkStatus.Connecting), statuses(connected))
        assertEquals(listOf(BleCommand.WriteLogin(7)), send(BleEvent.ServicesDiscovered))
        clock.nowMs += 44_000
        assertFalse(BleCommand.Disconnect in fire(BleTimer.Watchdog))
        clock.nowMs += 1_000
        assertTrue(BleCommand.Disconnect in fire(BleTimer.Watchdog))
    }

    @Test
    fun wakeLockIsReleasedAfterSixtySeconds() {
        start()
        val out = fire(BleTimer.WakeLock)
        assertEquals(listOf(BleCommand.ReleaseWakeLock, BleCommand.CancelTimer(BleTimer.WakeLock)), out)
        assertEquals(emptyList(), fire(BleTimer.WakeLock))
    }

    @Test
    fun wakeLockIsNotTakenTwice() {
        start()
        send(BleEvent.Disconnected)
        val out = fire(BleTimer.Backoff)
        assertEquals(1, out.count { it == BleCommand.AcquireWakeLock })
    }

    @Test
    fun unlockRefreshIsRequestedOnceWhenTheMarginIsReached() {
        val out = start(index = 1_899, limit = 2_000)
        assertFalse(BleCommand.RequestUnlockRefresh in out)
        upToNotifications()
        val first = deliver(1)
        assertEquals(1_900, machine.nextConnectionIndex)
        assertEquals(1, first.count { it == BleCommand.RequestUnlockRefresh })
        send(BleEvent.Disconnected)
        assertFalse(BleCommand.RequestUnlockRefresh in fire(BleTimer.Backoff))
    }

    @Test
    fun unlockRefreshIsRequestedAtStartWhenAlreadyShort() {
        assertTrue(BleCommand.RequestUnlockRefresh in start(index = 1_950, limit = 2_000))
    }

    @Test
    fun refreshedBuffersAllowANewRequestLater() {
        start(index = 1_950, limit = 2_000)
        send(BleEvent.UnlockRefreshed(4_000))
        upToNotifications()
        assertFalse(BleCommand.RequestUnlockRefresh in deliver(1))
    }

    @Test
    fun exhaustedBuffersWaitForARefreshBeforeConnecting() {
        val out = start(index = 2_000, limit = 2_000)
        assertTrue(BleCommand.RequestUnlockRefresh in out)
        assertFalse(BleCommand.ConnectDirect in out)
        assertEquals(listOf(LinkStatus.Waiting), statuses(out))
        assertTrue(BleCommand.ConnectDirect in send(BleEvent.UnlockRefreshed(4_000)))
    }

    @Test
    fun stopCancelsTimersClosesAndReleasesTheWakeLock() {
        start()
        val out = send(BleEvent.Stop)
        assertTrue(BleCommand.Close in out)
        assertTrue(BleCommand.ReleaseWakeLock in out)
        BleTimer.entries.forEach { assertTrue(BleCommand.CancelTimer(it) in out) }
        assertEquals(emptyList(), send(BleEvent.Disconnected))
        assertEquals(emptyList(), fire(BleTimer.Watchdog))
    }

    @Test
    fun stopWhileIdleDoesNothing() {
        assertEquals(emptyList(), send(BleEvent.Stop))
    }

    @Test
    fun stopWhileBackingOffDoesNotCloseAgain() {
        start()
        send(BleEvent.Disconnected)
        assertFalse(BleCommand.Close in send(BleEvent.Stop))
    }

    @Test
    fun fragmentsOutsideAStreamingSessionAreIgnored() {
        start()
        assertEquals(emptyList(), send(BleEvent.FragmentReceived(ByteArray(20))))
    }

    @Test
    fun deliveredPacketIsTheAssembledBytes() {
        start()
        upToNotifications()
        val out = deliver(3)
        val delivered = out.filterIsInstance<BleCommand.DeliverPacket>().single()
        assertContentEquals(ByteArray(46) { (it + 3).toByte() }, delivered.packet)
    }

    @Test
    fun restartAfterStopBeginsAFreshSession() {
        start(index = 5)
        send(BleEvent.Stop)
        assertTrue(BleCommand.ConnectDirect in start(index = 9))
    }
}
