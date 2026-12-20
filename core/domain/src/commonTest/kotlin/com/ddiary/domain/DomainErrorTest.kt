package com.ddiary.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

class DomainErrorTest {
    private val cause = IllegalStateException("glucose=5000 token=secret")

    private val errors: List<DomainError> = listOf(
        DomainError.Validation(DomainError.Field.GLUCOSE_VALUE),
        DomainError.NotFound(),
        DomainError.Duplicate(),
        DomainError.Storage(cause),
        DomainError.Network(cause),
        DomainError.Unauthorized(),
        DomainError.Unavailable(cause),
    )

    @Test
    fun validationTellsWhichInputWasRejected() {
        val fields = listOf(
            DomainError.Field.GLUCOSE_VALUE,
            DomainError.Field.EVENT_TIME,
            DomainError.Field.OUT_OF_RANGE_CONFIRMATION,
            DomainError.Field.INSULIN_UNITS,
            DomainError.Field.INSULIN_ID,
            DomainError.Field.INJECTION_SIDE,
            DomainError.Field.AIR_SHOT,
            DomainError.Field.MEAL_COMPONENTS,
            DomainError.Field.PORTION_FACTOR,
            DomainError.Field.MEAL_SOURCE,
            DomainError.Field.ACTIVITY_DURATION,
            DomainError.Field.ACTIVITY_NOTE,
            DomainError.Field.ACTIVITY_SOURCE,
        )

        assertEquals(fields, fields.map { DomainError.Validation(it).field })
    }

    @Test
    fun wrappingSubtypesPreserveTheOriginalCause() {
        assertSame(cause, DomainError.Storage(cause).cause)
        assertSame(cause, DomainError.Network(cause).cause)
        assertSame(cause, DomainError.Unavailable(cause).cause)
        assertNull(DomainError.NotFound().cause)
    }

    @Test
    fun messagesAreStaticPerSubtype() {
        assertEquals(
            listOf(
                "Invalid input",
                "Record not found",
                "Duplicate record",
                "Storage failure",
                "Network failure",
                "Unauthorized",
                "Service unavailable",
            ),
            errors.map { it.message },
        )
    }

    @Test
    fun toStringNeverLeaksTheCauseMessage() {
        errors.forEach { error ->
            val text = error.toString()
            assertFalse("5000" in text || "secret" in text, text)
        }
    }
}
