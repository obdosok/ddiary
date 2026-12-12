package com.ddiary.mealai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MealConfidence {
    @SerialName("high")
    HIGH,

    @SerialName("medium")
    MEDIUM,

    @SerialName("low")
    LOW,
}
