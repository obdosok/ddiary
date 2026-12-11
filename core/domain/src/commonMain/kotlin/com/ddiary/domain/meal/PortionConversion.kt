package com.ddiary.domain.meal

data class PortionConversion(
    val food: String,
    val unit: NaturalUnit,
    val gramsPerUnit: Double,
    val source: String,
)
