package com.ddiary.ui.full.model

private const val SOLID_RATE_MAX = 400
private const val LIQUID_RATE_MAX = 600
private const val RATE_MIN = 30
private const val LAG_MAX = 120

/** The three gastric emptying rows; input sanity bounds are whole numbers, never advice (UI spec 0019 section 2). */
enum class EmptyingKind(val min: Int, val max: Int, val error: ModelFieldError) {
    SOLID_RATE(RATE_MIN, SOLID_RATE_MAX, ModelFieldError.SOLID_RATE_RANGE),
    LIQUID_RATE(RATE_MIN, LIQUID_RATE_MAX, ModelFieldError.LIQUID_RATE_RANGE),
    SOLID_LAG(0, LAG_MAX, ModelFieldError.SOLID_LAG_RANGE),
}
