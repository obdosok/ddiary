package com.ddiary.domain

/** Messages are static so `message` and `toString` cannot leak health data (docs/specs/0001-core-domain.md). */
sealed class DomainError(message: String, cause: Throwable? = null) : Exception(message, cause) {

    /** An enum, not a string, so the rejected value cannot travel with the error. */
    enum class Field {
        GLUCOSE_VALUE,
        EVENT_TIME,
        OUT_OF_RANGE_CONFIRMATION,
        INSULIN_UNITS,
        INSULIN_ID,
        INJECTION_SIDE,
        AIR_SHOT,
        MEAL_COMPONENTS,
        PORTION_FACTOR,
        MEAL_SOURCE,
        ACTIVITY_DURATION,
        ACTIVITY_NOTE,
        ACTIVITY_SOURCE,
    }

    class Validation(val field: Field) : DomainError("Invalid input")

    class NotFound : DomainError("Record not found")

    class Duplicate : DomainError("Duplicate record")

    class Storage(cause: Throwable) : DomainError("Storage failure", cause)

    class Network(cause: Throwable) : DomainError("Network failure", cause)

    class Unauthorized : DomainError("Unauthorized")

    class Unavailable(cause: Throwable) : DomainError("Service unavailable", cause)
}
