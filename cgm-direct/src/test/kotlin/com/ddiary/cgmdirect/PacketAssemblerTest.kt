package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PacketAssemblerTest {
    private val clock = TestClock()
    private val assembler = PacketAssembler(clock)

    private fun packet(seed: Int) = ByteArray(46) { (it + seed).toByte() }

    private fun offerAll(p: ByteArray): AssemblyOutcome {
        assembler.offer(p.copyOfRange(0, 20))
        assembler.offer(p.copyOfRange(20, 38))
        return assembler.offer(p.copyOfRange(38, 46))
    }

    @Test
    fun threeFragmentsMakeOnePacket() {
        val p = packet(1)
        assertEquals(AssemblyOutcome.Partial, assembler.offer(p.copyOfRange(0, 20)))
        assertEquals(AssemblyOutcome.Partial, assembler.offer(p.copyOfRange(20, 38)))
        assertContentEquals(p, assertIs<AssemblyOutcome.Complete>(assembler.offer(p.copyOfRange(38, 46))).packet)
    }

    @Test
    fun identicalPacketIsDroppedOnce() {
        val p = packet(1)
        assertIs<AssemblyOutcome.Complete>(offerAll(p))
        assertEquals(AssemblyOutcome.Duplicate, offerAll(p))
        assertIs<AssemblyOutcome.Complete>(offerAll(packet(2)))
        assertIs<AssemblyOutcome.Complete>(offerAll(p))
    }

    @Test
    fun gapOverThreeSecondsDiscardsPartialPacket() {
        val p = packet(1)
        assembler.offer(p.copyOfRange(0, 20))
        clock.nowMs += 3_001
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(p.copyOfRange(20, 38)))
        assertIs<AssemblyOutcome.Complete>(offerAll(p))
    }

    @Test
    fun gapOfExactlyThreeSecondsKeepsPartialPacket() {
        val p = packet(1)
        assembler.offer(p.copyOfRange(0, 20))
        clock.nowMs += 3_000
        assertEquals(AssemblyOutcome.Partial, assembler.offer(p.copyOfRange(20, 38)))
    }

    @Test
    fun wrongSizeResetsAndIsReported() {
        val p = packet(1)
        assembler.offer(p.copyOfRange(0, 20))
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.WrongSize), assembler.offer(ByteArray(19)))
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(p.copyOfRange(20, 38)))
    }

    @Test
    fun emptyFragmentIsWrongSize() {
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.WrongSize), assembler.offer(ByteArray(0)))
    }

    @Test
    fun continuationWithoutStartIsOutOfOrder() {
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(ByteArray(18)))
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(ByteArray(8)))
    }

    @Test
    fun lastFragmentBeforeSecondIsOutOfOrderAndResets() {
        val p = packet(1)
        assembler.offer(p.copyOfRange(0, 20))
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(p.copyOfRange(38, 46)))
        assertIs<AssemblyOutcome.Complete>(offerAll(p))
    }

    @Test
    fun secondFirstFragmentRestartsThePacket() {
        val p = packet(1)
        assembler.offer(ByteArray(20))
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(p.copyOfRange(0, 20)))
        assembler.offer(p.copyOfRange(20, 38))
        assertContentEquals(p, assertIs<AssemblyOutcome.Complete>(assembler.offer(p.copyOfRange(38, 46))).packet)
    }

    @Test
    fun resetDiscardsPartialPacket() {
        val p = packet(1)
        assembler.offer(p.copyOfRange(0, 20))
        assembler.reset()
        assertEquals(AssemblyOutcome.Rejected(FragmentFault.OutOfOrder), assembler.offer(p.copyOfRange(20, 38)))
    }
}
