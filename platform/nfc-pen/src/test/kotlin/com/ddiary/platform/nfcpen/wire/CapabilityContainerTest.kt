package com.ddiary.platform.nfcpen.wire

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class CapabilityContainerTest {
    private val valid = hex("00 0F 20 00 3B 00 34 04 06 E1 04 FF FF 00 00")

    @Test
    fun parsesHeaderAndSizes() {
        val parsed = assertIs<CapabilityContainer.Parsed>(CapabilityContainer.parse(valid))
        assertEquals(15, parsed.cclen)
        assertEquals(0x20, parsed.mappingVersion)
        assertEquals(0x003B, parsed.mle)
        assertEquals(0x0034, parsed.mlc)
    }

    @Test
    fun acceptsSizesAboveTheApduLimit() {
        val parsed = assertIs<CapabilityContainer.Parsed>(
            CapabilityContainer.parse(hex("00 0F 20 01 00 02 00 04 06 E1 04 FF FF 00 00")),
        )
        assertEquals(256, parsed.mle)
        assertEquals(512, parsed.mlc)
    }

    @Test
    fun rejectsShortInputAndCclenBelowTheHeader() {
        for (cut in 0 until valid.size) {
            assertIs<CapabilityContainer.Malformed>(CapabilityContainer.parse(valid.copyOf(cut)))
        }
        assertIs<CapabilityContainer.Malformed>(
            CapabilityContainer.parse(hex("00 0E 20 00 3B 00 34 04 06 E1 04 FF FF 00")),
        )
    }

    @Test
    fun acceptsALongerContainerOfWhichOnlyTheHeaderIsRead() {
        val parsed = assertIs<CapabilityContainer.Parsed>(
            CapabilityContainer.parse(hex("00 17 20 00 3B 00 34 04 06 E1 04 FF FF 00 00")),
        )
        assertEquals(0x17, parsed.cclen)
    }

    @Test
    fun rejectsZeroOrUnusableMaximumSizes() {
        assertIs<CapabilityContainer.Malformed>(
            CapabilityContainer.parse(hex("00 0F 20 00 00 00 34 04 06 E1 04 FF FF 00 00")),
        )
        assertIs<CapabilityContainer.Malformed>(
            CapabilityContainer.parse(hex("00 0F 20 00 3B 00 00 04 06 E1 04 FF FF 00 00")),
        )
        assertIs<CapabilityContainer.Malformed>(
            CapabilityContainer.parse(hex("00 0F 20 00 3B 00 02 04 06 E1 04 FF FF 00 00")),
        )
    }
}
