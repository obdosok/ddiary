package com.ddiary.cgmdirect

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Oop2ReplyParserTest {
    @Test
    fun framReplyKeepsFullPrecisionValues() {
        val image = syntheticImage()
        val json = framReplyJson(image, trend = listOf(101.123456789))
        val reply = assertNotNull(Oop2ReplyParser.fram(json))
        assertEquals(PID, reply.rowId)
        assertContentEquals(image, reply.decodedBuffer)
        assertEquals(listOf(101.123456789), reply.trendBg)
        assertEquals(32, reply.historicBg?.size)
    }

    @Test
    fun missingOptionalFieldsAreNull() {
        val reply = assertNotNull(Oop2ReplyParser.fram("""{"ROW_ID":7}"""))
        assertNull(reply.decodedBuffer)
        assertNull(reply.trendBg)
    }

    @Test
    fun unparsableRepliesGiveNull() {
        assertNull(Oop2ReplyParser.fram(null))
        assertNull(Oop2ReplyParser.fram("not json"))
        assertNull(Oop2ReplyParser.fram("""{"DecodedBuffer":"AAAA"}"""))
        assertNull(Oop2ReplyParser.fram("""{"ROW_ID":7,"DecodedBuffer":"***"}"""))
        assertNull(Oop2ReplyParser.fram("""{"ROW_ID":7,"TrendBg":["x"]}"""))
    }

    @Test
    fun credentialsReplyDecodesBuffers() {
        val json = credentialsJson(7, byteArrayOf(1, 2), byteArrayOf(3), listOf(byteArrayOf(4, 5)))
        val reply = assertNotNull(Oop2ReplyParser.credentials(json))
        assertContentEquals(byteArrayOf(1, 2), reply.nfcUnlockBuffer)
        assertContentEquals(byteArrayOf(3), reply.btUnlockBuffer)
        assertEquals(1, reply.btUnlockBufferArray?.size)
        assertContentEquals(byteArrayOf(4, 5), reply.btUnlockBufferArray?.get(0))
        assertEquals("ABBOTT", reply.deviceName)
    }

    @Test
    fun parsedRepliesNeverPrintTheirContent() {
        val reply = assertNotNull(Oop2ReplyParser.fram(framReplyJson(syntheticImage())))
        assertEquals("Oop2FramReply(redacted)", reply.toString())
    }
}
