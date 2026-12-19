package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals

class Oop2PinTest {
    private val logger = RecordingLogger()
    private val store = FakePinStore()
    private val signature = FakeSignature("aa11")
    private val pin = Oop2Pin(signature, store, testLog(logger))

    @Test
    fun firstUsePinsTheInstalledDigest() {
        assertEquals(Oop2Trust.Trusted, pin.check())
        assertEquals("aa11", store.value)
    }

    @Test
    fun theSameDigestStaysTrusted() {
        store.value = "aa11"
        assertEquals(Oop2Trust.Trusted, pin.check())
        assertEquals(emptyList(), logger.codes)
    }

    @Test
    fun aChangedDigestStopsAndStaysStoppedUntilTheUserTrustsIt() {
        store.value = "aa11"
        signature.digest = "bb22"
        assertEquals(Oop2Trust.SignatureChanged("aa11", "bb22"), pin.check())
        assertEquals(Oop2Trust.SignatureChanged("aa11", "bb22"), pin.check())
        assertEquals("aa11", store.value)

        assertEquals(Oop2Trust.Trusted, pin.trustCurrent())
        assertEquals("bb22", store.value)
        assertEquals(Oop2Trust.Trusted, pin.check())
    }

    @Test
    fun theChangeIsLoggedAsACodeOncePerCheck() {
        store.value = "aa11"
        signature.digest = "bb22"
        pin.check()
        assertEquals(listOf("cgm_direct.oop2_signature_changed"), logger.codes)
    }

    @Test
    fun notInstalledIsReported() {
        signature.digest = null
        assertEquals(Oop2Trust.NotInstalled, pin.check())
        assertEquals(Oop2Trust.NotInstalled, pin.trustCurrent())
    }

    @Test
    fun aReadFailureIsSurfacedOnceAndNothingIsPinned() {
        store.failRead = true
        assertEquals(Oop2Trust.StorageFailed, pin.check())
        assertEquals(listOf("cgm_direct.oop2_pin_storage_failed"), logger.codes)
        assertEquals(null, store.value)
    }

    @Test
    fun aWriteFailureOnFirstUseIsNotTrust() {
        store.failWrite = true
        assertEquals(Oop2Trust.StorageFailed, pin.check())
        assertEquals(listOf("cgm_direct.oop2_pin_storage_failed"), logger.codes)
    }

    @Test
    fun aWriteFailureOnExplicitTrustKeepsTheOldPin() {
        store.value = "aa11"
        signature.digest = "bb22"
        store.failWrite = true
        assertEquals(Oop2Trust.StorageFailed, pin.trustCurrent())
        assertEquals("aa11", store.value)
    }
}
