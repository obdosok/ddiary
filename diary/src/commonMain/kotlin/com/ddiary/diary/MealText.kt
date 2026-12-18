package com.ddiary.diary

/** A meal's text: the typed name, else the component names joined with ", " (UI spec 0003 section 2a). */
fun mealTextOrAuto(text: String, componentNames: List<String>): String =
    text.takeIf { it.isNotBlank() } ?: componentNames.joinToString(", ")
