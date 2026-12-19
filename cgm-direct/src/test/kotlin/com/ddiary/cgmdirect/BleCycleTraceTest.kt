package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BleCycleTraceTest {
    @Test
    fun anUnproductiveConnectionNamesTheLastStepAndTheFragmentCount() {
        val trace = BleCycleTrace()
        trace.observe(BleEvent.Connected)
        trace.observe(BleEvent.ServicesDiscovered)
        trace.observe(BleEvent.LoginWritten(true))
        trace.observe(BleEvent.NotificationsEnabled(true))
        trace.observe(BleEvent.FragmentReceived(ByteArray(2)))
        assertEquals("cgm_direct.ble_unproductive.notify_ok.f1", trace.closed())
    }

    @Test
    fun aConnectionWithAPacketLogsNothingAndASecondCloseLogsNothing() {
        val trace = BleCycleTrace()
        trace.observe(BleEvent.Connected)
        trace.packetDelivered()
        assertNull(trace.closed())
        assertNull(trace.closed())
    }

    @Test
    fun aMissingLoginBufferNamesWhereTheIndexFell() {
        val trace = BleCycleTrace()
        trace.observe(BleEvent.Connected)
        trace.observe(BleEvent.ServicesDiscovered)
        trace.noLogin(7, UnlockWindow(2, listOf(ByteArray(4))))
        assertEquals("cgm_direct.ble_unproductive.no_login_after_window.f0", trace.closed())
    }
}
