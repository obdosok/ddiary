package com.ddiary.platform.keystore

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull

class SecretBlobTest {
    @Test
    fun roundTrips() {
        val decoded = SecretBlob.decode(SecretBlob.encode(CipherText(byteArrayOf(7, 8), byteArrayOf(1, 2, 3))))!!
        assertContentEquals(byteArrayOf(7, 8), decoded.iv)
        assertContentEquals(byteArrayOf(1, 2, 3), decoded.bytes)
    }

    @Test
    fun rejectsUnknownVersionTruncationAndEmptyBody() {
        assertNull(SecretBlob.decode(byteArrayOf(2, 1, 5, 5)))
        assertNull(SecretBlob.decode(byteArrayOf(1)))
        assertNull(SecretBlob.decode(byteArrayOf(1, 3, 1, 2)))
        assertNull(SecretBlob.decode(byteArrayOf(1, 2, 1, 2)))
    }
}
