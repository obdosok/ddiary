package com.ddiary.common

/** Separates expected states (`INFO`/`WARN`) from real failures (`ERROR`) (ADR 0008 Decision 7). */
enum class Severity { DEBUG, INFO, WARN, ERROR }
