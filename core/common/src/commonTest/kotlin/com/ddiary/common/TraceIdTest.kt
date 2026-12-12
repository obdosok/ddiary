package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TraceIdTest {

    @Test
    fun acceptsLowercaseHyphenatedIdsIssuedByIdGenerator() {
        val generator: IdGenerator = SequentialIdGenerator()

        val traceId = TraceId(generator.nextId())

        assertEquals("id-1", traceId.value)
        assertEquals(
            "550e8400-e29b-41d4-a716-446655440000",
            TraceId("550e8400-e29b-41d4-a716-446655440000").value,
        )
        assertEquals(TraceId("id-1"), TraceId("id-1"))
    }

    @Test
    fun rejectsIdsOutsideTheDocumentedFormat() {
        val invalid = listOf(
            "",
            " ",
            "id-1 ",
            " id-1",
            "ID-1",
            "id--1",
            "id-1\n",
            "id_1",
            "id.1",
        )
        for (value in invalid) {
            assertFailsWith<IllegalArgumentException>("Expected rejection for '$value'") { TraceId(value) }
        }
    }
}
