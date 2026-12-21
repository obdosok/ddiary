package com.ddiary.forecast.cli

import com.ddiary.forecast.BacktestCase

/** The cases built from a diary and the number of grid origins that had too few readings. */
data class BuiltCases(val cases: List<BacktestCase>, val skippedOrigins: Int)
