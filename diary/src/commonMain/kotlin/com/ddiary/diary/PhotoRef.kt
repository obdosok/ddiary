package com.ddiary.diary

/**
 * Opaque reference to a private meal photo file, `<uuid>.jpg` (architecture 4.6; docs/specs/0004-diary.md).
 * Only [parse] and [fromUuid] build one, so a ref can never be a path: no separator, no `..`.
 */
class PhotoRef private constructor(val value: String) {
    override fun equals(other: Any?): Boolean = other is PhotoRef && other.value == value

    override fun hashCode(): Int = value.hashCode()

    override fun toString(): String = "PhotoRef"

    companion object {
        private val PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.jpg")

        /** The stored string back to a ref, or `null` when it is not a lower-case `<uuid>.jpg`. */
        fun parse(raw: String): PhotoRef? = if (PATTERN.matches(raw)) PhotoRef(raw) else null

        /** A fresh ref for a lower-case [uuid]; `null` when [uuid] is not one. */
        fun fromUuid(uuid: String): PhotoRef? = parse("$uuid.jpg")
    }
}
