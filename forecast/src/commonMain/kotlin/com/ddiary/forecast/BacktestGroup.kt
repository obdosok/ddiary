package com.ddiary.forecast

/** Case groups: all cases, or by whether a meal near the origin is slow (docs/specs/0012-forecast.md rule 10). */
enum class BacktestGroup { ALL, SLOW, FAST, NO_MEAL }
