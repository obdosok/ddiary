package com.ddiary.mealai

/**
 * Deterministic request digest used as the cache key (docs/specs/0002-meal-ai.md, `MealAnalysisCache`
 * Port). A 64-bit FNV-1a over a length-prefixed encoding, so field boundaries cannot shift. It identifies
 * repeated requests; it is not a security hash.
 */
object MealRequestHash {
    private const val FNV_OFFSET_BASIS: ULong = 0xcbf29ce484222325uL
    private const val FNV_PRIME: ULong = 0x100000001b3uL
    private const val HEX_DIGITS = 16
    private const val ABSENT_LENGTH: Int = -1
    private const val LENGTH_BYTES = 4
    private const val BITS_PER_BYTE = 8
    private const val BYTE_MASK = 0xFF

    fun of(fingerprint: MealRequestFingerprint): String {
        var state = FNV_OFFSET_BASIS
        fun field(bytes: ByteArray?) {
            val length = bytes?.size ?: ABSENT_LENGTH
            for (index in LENGTH_BYTES - 1 downTo 0) {
                state = step(state, (length shr (index * BITS_PER_BYTE)) and BYTE_MASK)
            }
            bytes?.forEach { state = step(state, it.toInt() and BYTE_MASK) }
        }
        field(fingerprint.mode.code.encodeToByteArray())
        field(fingerprint.text?.encodeToByteArray())
        field(fingerprint.refinement?.previousDraftJson?.encodeToByteArray())
        field(fingerprint.refinement?.clarification?.encodeToByteArray())
        field(fingerprint.photos.size.toString().encodeToByteArray())
        fingerprint.photos.forEach { field(it) }
        field(fingerprint.languageTag.encodeToByteArray())
        field(fingerprint.providerHost.encodeToByteArray())
        field(fingerprint.model.encodeToByteArray())
        return state.toString(HEX_DIGITS).padStart(HEX_DIGITS, '0')
    }

    internal fun fnv1a64(bytes: ByteArray): ULong =
        bytes.fold(FNV_OFFSET_BASIS) { state, byte -> step(state, byte.toInt() and BYTE_MASK) }

    private fun step(state: ULong, byte: Int): ULong = (state xor byte.toULong()) * FNV_PRIME
}
