package com.ddiary.diary

import com.ddiary.domain.meal.Macronutrients

/** A packaged food with normalized per-100 g macros; `kcal` is always recomputed by [Macronutrients]. */
data class FoodProduct(
    val barcode: Barcode,
    val name: String,
    val brand: String?,
    val per100g: Macronutrients,
    val servingSizeGrams: Double?,
    val provider: String,
)
