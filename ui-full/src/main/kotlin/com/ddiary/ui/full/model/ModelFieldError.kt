package com.ddiary.ui.full.model

/** The reason a typed value is refused; each maps to one message of UI spec 0019 section 6. */
enum class ModelFieldError {
    WEIGHT_RANGE,
    NOT_POSITIVE,
    TIMING_ORDER,
    SOLID_RATE_RANGE,
    LIQUID_RATE_RANGE,
    SOLID_LAG_RANGE,
}
