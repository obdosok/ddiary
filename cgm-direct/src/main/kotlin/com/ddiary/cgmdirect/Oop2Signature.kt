package com.ddiary.cgmdirect

/** Source of the installed OOP2 app's signing-certificate digest. */
interface Oop2Signature {
    /** Lowercase hex SHA-256, or null when OOP2 is not installed. */
    fun currentDigest(): String?
}
