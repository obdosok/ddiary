package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MealTexture

fun MealFormController.onComponentBasisChanged(key: Long, per100g: Boolean) =
    reshapeComponent(key, { it.copy(overWeight = null) }) { it.withBasis(per100g, environment.formatter) }

fun MealFormController.onComponentGramsChanged(key: Long, text: String) =
    reshapeComponent(key, { it.copy(grams = null, overWeight = null) }) {
        it.withGramsText(text, environment.formatter)
    }

fun MealFormController.onComponentSizeSelected(key: Long, size: MealSize) =
    reshapeComponent(key, { it.copy(grams = null, overWeight = null) }) {
        it.withSize(size, environment.formatter)
    }

fun MealFormController.onComponentTextureSelected(key: Long, texture: MealTexture) =
    changeComponent(key, { it }) { it.copy(texture = if (it.texture == texture) null else texture) }

private fun MealFormController.reshapeComponent(
    key: Long,
    clearError: (MealComponentErrors) -> MealComponentErrors,
    transform: (MealComponentDraft) -> MealComponentDraft,
) = edit { meal -> meal.editComponent(key, clearError, preserveExact = false, transform = transform) }
