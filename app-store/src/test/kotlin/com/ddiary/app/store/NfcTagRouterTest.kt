package com.ddiary.app.store

import com.ddiary.common.Clock
import kotlin.test.Test
import kotlin.test.assertEquals

class NfcTagRouterTest {
    private val clock = MutableClock()
    private val log = mutableListOf<String>()

    private fun reader(name: String, accepts: Set<String>) =
        NfcTagReader<String>(canRead = { it in accepts }, read = { log += "$name:$it" })

    @Test
    fun theFirstReaderThatCanReadTheTagWins() {
        val router = NfcTagRouter(listOf(reader("pen", setOf("a", "b")), reader("libre", setOf("b", "c"))), clock)

        router.onTag("b")

        assertEquals(listOf("pen:b"), log)
    }

    @Test
    fun aLaterReaderTakesTheTagTheEarlierOneCannotRead() {
        val router = NfcTagRouter(listOf(reader("pen", setOf("a")), reader("libre", setOf("c"))), clock)

        router.onTag("c")

        assertEquals(listOf("libre:c"), log)
    }

    @Test
    fun aTagNoReaderCanReadIsIgnored() {
        val router = NfcTagRouter(listOf(reader("pen", setOf("a"))), clock)

        router.onTag("z")

        assertEquals(emptyList(), log)
    }

    @Test
    fun aTagWithinFourSecondsOfTheLastAcceptedTagIsIgnored() {
        val router = NfcTagRouter(listOf(reader("pen", setOf("a"))), clock)

        router.onTag("a")
        clock.nowMs += NfcTagRouter.GUARD_MS - 1
        router.onTag("a")

        assertEquals(listOf("pen:a"), log)
    }

    @Test
    fun aTagFourSecondsAfterTheLastAcceptedTagIsRead() {
        val router = NfcTagRouter(listOf(reader("pen", setOf("a"))), clock)

        router.onTag("a")
        clock.nowMs += NfcTagRouter.GUARD_MS
        router.onTag("a")

        assertEquals(listOf("pen:a", "pen:a"), log)
    }

    @Test
    fun anIgnoredTagDoesNotStartTheGuardWindow() {
        val router = NfcTagRouter(listOf(reader("pen", setOf("a"))), clock)

        router.onTag("z")
        clock.nowMs += 1
        router.onTag("a")

        assertEquals(listOf("pen:a"), log)
    }

    private class MutableClock(var nowMs: Long = 1_000_000L) : Clock {
        override fun nowUtcEpochMs(): Long = nowMs

        override fun currentUtcOffsetSeconds(): Int = 0
    }
}
