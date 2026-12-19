package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class Type4ResponseTest {
    @Test
    fun parsesSuccessBody() {
        val response = assertIs<Type4Response.Success>(Type4Response.parse(hex("00 0F 20 00 3B 00 34 90 00")))
        assertContentEquals(hex("00 0F 20 00 3B 00 34"), response.body)
    }

    @Test
    fun acceptsEmptySuccessBody() {
        val response = assertIs<Type4Response.Success>(Type4Response.parse(hex("90 00")))
        assertContentEquals(ByteArray(0), response.body)
    }

    @Test
    fun reportsNonSuccessStatusWord() {
        val response = assertIs<Type4Response.Failure>(Type4Response.parse(hex("AA BB 6A 82")))
        assertEquals(0x6A, response.sw1)
        assertEquals(0x82, response.sw2)
        assertEquals(0x6A82, response.statusWord)
    }

    @Test
    fun treatsAnythingBut9000AsFailure() {
        val response = assertIs<Type4Response.Failure>(Type4Response.parse(hex("90 01")))
        assertEquals(0x9001, response.statusWord)
    }

    @Test
    fun rejectsResponsesShorterThanAStatusWord() {
        assertIs<Type4Response.Truncated>(Type4Response.parse(ByteArray(0)))
        assertIs<Type4Response.Truncated>(Type4Response.parse(hex("90")))
    }

    @Test
    fun rejectsEveryPrefixOfAValidResponseWithoutThrowing() {
        val valid = hex("00 0F 20 00 3B 00 34 90 00")
        for (cut in 0 until valid.size) {
            val parsed = Type4Response.parse(valid.copyOf(cut))
            if (cut < 2) assertIs<Type4Response.Truncated>(parsed)
        }
    }
}
