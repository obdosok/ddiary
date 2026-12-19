package com.ddiary.cgmdirect

import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.Signature
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidAdaptersTest {
    private val app = RuntimeEnvironment.getApplication()
    private val channel = AndroidOop2Channel(app)

    @Test
    fun theBroadcastIsExplicitToTheOop2PackageAndIncludesStoppedPackages() {
        val extras = mapOf("n" to 5, "s" to "x", "l" to 9L, "b" to byteArrayOf(1))
        channel.send("com.eveningoutpost.dexdrip.LIBRE_DATA", extras)
        val intent = shadowOf(app).broadcastIntents.single()
        assertEquals("com.hg4.oopalgorithm.oopalgorithm2", intent.`package`)
        assertEquals("com.eveningoutpost.dexdrip.LIBRE_DATA", intent.action)
        assertTrue(intent.flags and Intent.FLAG_INCLUDE_STOPPED_PACKAGES != 0)
        assertEquals(5, intent.getIntExtra("n", 0))
        assertEquals("x", intent.getStringExtra("s"))
        assertEquals(9L, intent.getLongExtra("l", 0))
        assertContentEquals(byteArrayOf(1), intent.getByteArrayExtra("b"))
    }

    @Test
    fun anUnsupportedExtraTypeIsRejected() {
        val failure = runCatching { channel.send("a", mapOf("x" to 1.5)) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun theReceiverIsRegisteredOnlyWhileTheHandleIsOpenAndPassesTheJsonExtra() {
        val received = mutableListOf<String?>()
        val baseline = shadowOf(app).registeredReceivers.size
        val handle = channel.listen("reply.action") { received += it }
        assertEquals(baseline + 1, shadowOf(app).registeredReceivers.size)

        app.sendBroadcast(Intent("reply.action").putExtra("json", "{}"))
        app.sendBroadcast(Intent("reply.action"))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(listOf("{}", null), received)

        handle.close()
        assertEquals(baseline, shadowOf(app).registeredReceivers.size)
        app.sendBroadcast(Intent("reply.action").putExtra("json", "late"))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(2, received.size)
    }

    @Test
    fun anAbsentOop2HasNoDigest() {
        assertNull(AndroidOop2Signature(app).currentDigest())
    }

    @Test
    @Config(sdk = [27])
    fun theLegacySignatureDigestIsTheSha256OfTheCertificate() {
        val cert = byteArrayOf(1, 2, 3)
        val info = PackageInfo().apply {
            packageName = "com.hg4.oopalgorithm.oopalgorithm2"
            signatures = arrayOf(Signature(cert))
        }
        shadowOf(app.packageManager).installPackage(info)
        val expected = MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02x".format(it) }
        assertEquals(expected, AndroidOop2Signature(app).currentDigest())
    }
}
