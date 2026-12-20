package com.ddiary.insights

/** 96 bins of 15 local minutes; a bin is `null` when its values come from fewer than 5 days. */
data class AmbulatoryGlucoseProfile(val bins: List<AgpBin?>) {
    init {
        require(bins.size == AGP_BIN_COUNT) { "An AGP has exactly $AGP_BIN_COUNT bins" }
    }
}

internal const val AGP_BIN_COUNT = 96
