package com.ddiary.domain

/** App locale preference for UI and `:meal-ai` prompt localization (see docs/specs/0001-core-domain.md). */
sealed interface AppLocale {
    data object SystemDefault : AppLocale

    class Explicit(languageTag: String) : AppLocale {
        val languageTag: String = languageTag.trim()

        init {
            require(this.languageTag.isNotBlank()) { "AppLocale languageTag must not be blank" }
        }

        override fun equals(other: Any?): Boolean =
            this === other || (other is Explicit && languageTag == other.languageTag)

        override fun hashCode(): Int = languageTag.hashCode()

        override fun toString(): String = "AppLocale.Explicit($languageTag)"
    }
}
