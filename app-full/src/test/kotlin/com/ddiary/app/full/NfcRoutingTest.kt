package com.ddiary.app.full

import com.ddiary.cgmdirect.Libre2Reader
import com.ddiary.cgmdirect.Oop2Bridge
import com.ddiary.cgmdirect.Oop2Pin
import kotlin.test.Test
import kotlin.test.assertEquals

class NfcRoutingTest {
    private val clock = CgmTestClock()
    private val log = cgmLog(clock)
    private val pin = Oop2Pin(FakeOop2Signature(), FakeOop2PinStore(), log)
    private val libre = Libre2Reader(Oop2Bridge(FakeOop2Channel(), pin, log, 1), FakeTransportStore(), clock, log)
    private val routed = mutableListOf<String>()

    private val router = fullNfcRouter(
        libre = NfcTagReader<List<String>>({ libre.canRead(it.toTypedArray()) }) { routed += "libre" },
        pen = NfcTagReader({ "android.nfc.tech.IsoDep" in it }) { routed += "pen" },
        clock = clock,
    )

    @Test
    fun anNfcVTagGoesToTheLibreReader() {
        router.onTag(listOf("android.nfc.tech.NfcV", "android.nfc.tech.NdefFormatable"))

        assertEquals(listOf("libre"), routed)
    }

    @Test
    fun anIsoDepTagGoesToThePenReader() {
        router.onTag(listOf("android.nfc.tech.IsoDep", "android.nfc.tech.NfcA"))

        assertEquals(listOf("pen"), routed)
    }

    @Test
    fun aTagThatIsNeitherIsIgnored() {
        router.onTag(listOf("android.nfc.tech.NfcA"))

        assertEquals(emptyList(), routed)
    }
}
