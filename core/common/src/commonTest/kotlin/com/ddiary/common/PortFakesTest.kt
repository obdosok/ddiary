package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals

class PortFakesTest {

    @Test
    fun fakeClockReportsOnlyTheTimeAndOffsetItWasGiven() {
        val fake = FakeClock(epochMs = 1_000L, offsetSeconds = 3_600)
        val clock: Clock = fake

        assertEquals(1_000L, clock.nowUtcEpochMs())
        assertEquals(3_600, clock.currentUtcOffsetSeconds())

        fake.epochMs = 61_000L
        fake.offsetSeconds = 7_200

        assertEquals(61_000L, clock.nowUtcEpochMs())
        assertEquals(7_200, clock.currentUtcOffsetSeconds())
    }

    @Test
    fun fakeResolverReturnsTheOffsetInForceAtTheAskedInstant() {
        val resolver: LocalOffsetResolver =
            FakeLocalOffsetResolver(transitionEpochMs = 5_000L, offsetBefore = 3_600, offsetFrom = 7_200)

        assertEquals(3_600, resolver.offsetSecondsAt(4_999L))
        assertEquals(7_200, resolver.offsetSecondsAt(5_000L))
    }

    @Test
    fun sequentialIdGeneratorIssuesPredictableDistinctIds() {
        val ids: IdGenerator = SequentialIdGenerator()

        assertEquals(listOf("id-1", "id-2", "id-3"), List(3) { ids.nextId() })
    }
}
