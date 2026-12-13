package com.ddiary.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RedactedErrorTest {

    @Test
    fun fromBuildsTypeNameAndRedactedTraceFromTheThrowable() {
        val error = RedactedError.from(IllegalStateException("glucose 14.2 mmol/L"))

        assertEquals("java.lang.IllegalStateException", error.typeName)
        assertTrue(error.stackTrace.contains("[redacted]"), "Missing redaction token: ${error.stackTrace}")
        assertTrue(error.stackTrace.contains("RedactedErrorTest.kt"), "Missing stack frame: ${error.stackTrace}")
        assertFalse(error.stackTrace.contains("14.2"), "Message leaked: ${error.stackTrace}")
    }

    @Test
    fun fromKeepsCauseTypesWhileRedactingEveryMessage() {
        val cause = IllegalStateException("secret dose 12.5 U")
        val error = RedactedError.from(RuntimeException("entry failed", cause))

        assertEquals("java.lang.RuntimeException", error.typeName)
        assertTrue(
            error.stackTrace.contains("java.lang.IllegalStateException"),
            "Missing cause type: ${error.stackTrace}",
        )
        assertFalse(error.stackTrace.contains("12.5"), "Cause message leaked: ${error.stackTrace}")
        assertFalse(error.stackTrace.contains("entry failed"), "Outer message leaked: ${error.stackTrace}")
    }

    @Test
    fun equalForTheSameThrowableSoRecordsCompareByValue() {
        val throwable = IllegalStateException("write failed")

        assertEquals(RedactedError.from(throwable), RedactedError.from(throwable))
    }

    @Test
    fun fromFallsBackToAFixedTypeNameWhenTheClassHasNoQualifiedName() {
        val anonymous = object : RuntimeException("secret glucose 11.1 mmol/L") {}

        val error = RedactedError.from(anonymous)

        assertEquals("Throwable", error.typeName)
        assertFalse(error.stackTrace.contains("11.1"), "Message leaked: ${error.stackTrace}")
    }

    @Test
    fun fromUsesTheSimpleNameForLocalClasses() {
        class LocalThrowable : RuntimeException("secret dose 3.5 U")

        val error = RedactedError.from(LocalThrowable())

        assertEquals("LocalThrowable", error.typeName)
        assertFalse(error.stackTrace.contains("3.5"), "Message leaked: ${error.stackTrace}")
    }
}
