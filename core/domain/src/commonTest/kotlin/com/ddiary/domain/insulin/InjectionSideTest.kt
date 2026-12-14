package com.ddiary.domain.insulin

import kotlin.test.Test
import kotlin.test.assertEquals

class InjectionSideTest {

    @Test
    fun hasExactlyLeftAndRight() {
        assertEquals(listOf("LEFT", "RIGHT"), InjectionSide.entries.map { it.name })
    }
}
