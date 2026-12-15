package com.ddiary.domain.insulin

/** Kind of an insulin dose reported by a source; `PRIME` is a priming shot that did not enter the body. */
enum class InsulinKind {
    BOLUS,
    BASAL,
    PRIME,
}
