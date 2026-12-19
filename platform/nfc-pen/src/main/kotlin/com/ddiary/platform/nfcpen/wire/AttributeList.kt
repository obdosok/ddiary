package com.ddiary.platform.nfcpen.wire

/** IEEE 11073 attribute list: `count` entries of attribute id `u16` and a len-prefixed value (spec 0005 5.1). */
sealed interface AttributeList {
    data class Decoded(val attributes: List<Attribute>) : AttributeList

    data class Malformed(val reason: Reason) : AttributeList

    data class Attribute(val id: Int, val value: ByteArray)

    enum class Reason { InvalidCount, LengthOverrun, TrailingBytes }

    companion object {
        fun parse(bytes: ByteArray, count: Int): AttributeList {
            if (count < 0) return Malformed(Reason.InvalidCount)
            val reader = ByteReader(bytes)
            val attributes = mutableListOf<Attribute>()
            var index = 0
            var failure: Reason? = null
            while (index < count && failure == null) {
                val id = reader.readU16()
                val value = id?.let { reader.readLengthPrefixed() }
                if (id == null || value == null) {
                    failure = Reason.LengthOverrun
                } else {
                    attributes += Attribute(id, value)
                    index++
                }
            }
            val reason = failure
            return when {
                reason != null -> Malformed(reason)
                reader.remaining != 0 -> Malformed(Reason.TrailingBytes)
                else -> Decoded(attributes)
            }
        }
    }
}
