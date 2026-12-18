package com.ddiary.ui.screen.settings

/** A typed secret that never prints itself, so a logged or dumped state cannot leak the key. */
class SecretText(val value: String = "") {
    override fun toString(): String = "SecretText(***)"

    override fun equals(other: Any?): Boolean = other is SecretText && value == other.value

    override fun hashCode(): Int = value.hashCode()
}
