package com.ddiary.ui.screen.composer

sealed interface MealAiGate {
    data object SetUp : MealAiGate

    data class Consent(val providerName: String, val host: String) : MealAiGate
}
