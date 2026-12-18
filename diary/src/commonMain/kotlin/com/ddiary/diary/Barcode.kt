package com.ddiary.diary

private const val BARCODE_MIN_DIGITS = 8
private const val BARCODE_MAX_DIGITS = 14

/** A product barcode: 8 to 14 ASCII digits (EAN-8, UPC-A, EAN-13, GTIN-14); nothing else can reach a provider URL. */
@JvmInline
value class Barcode(val value: String) {
    init {
        require(value.length in BARCODE_MIN_DIGITS..BARCODE_MAX_DIGITS && value.all { it in '0'..'9' }) {
            "Barcode must be $BARCODE_MIN_DIGITS to $BARCODE_MAX_DIGITS digits"
        }
    }

    /** Never prints the digits, so a barcode cannot leak through string templates or logs. */
    override fun toString(): String = "Barcode(***)"

    companion object {
        /** Returns `null` for scanner text that is not a valid barcode. */
        fun parseOrNull(text: String): Barcode? = try {
            Barcode(text.trim())
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
