package com.ddiary.data

/** Kotlin-side lowercase keys for Unicode-safe meal and component text search (D157). */
internal fun componentNameKey(name: String): String = name.trim().lowercase()

internal fun mealSearchKey(text: String, componentNames: List<String>): String =
    (text + " " + componentNames.joinToString(" ")).trim().lowercase()
