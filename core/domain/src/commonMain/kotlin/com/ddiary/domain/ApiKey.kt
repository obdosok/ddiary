package com.ddiary.domain

/** BYO API key value type that masks secrets in string representations (see docs/specs/0001-core-domain.md). */
class ApiKey(val value: String) {
    init {
        require(value.isNotBlank()) { "API key must not be blank" }
        require(value.none { it.isWhitespace() || isAsciiControl(it) }) {
            "API key must not contain whitespace or control characters"
        }
    }

    override fun toString(): String = "ApiKey(***)"

    override fun equals(other: Any?): Boolean =
        this === other || (other is ApiKey && value == other.value)

    override fun hashCode(): Int = value.hashCode()

    private companion object {
        const val ASCII_SPACE_CODE: Int = 0x20
        const val ASCII_DEL_CODE: Int = 0x7F

        fun isAsciiControl(char: Char): Boolean = char.code < ASCII_SPACE_CODE || char.code == ASCII_DEL_CODE
    }
}
