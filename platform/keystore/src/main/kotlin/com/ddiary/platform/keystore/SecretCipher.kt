package com.ddiary.platform.keystore

internal class CipherText(val iv: ByteArray, val bytes: ByteArray)

/** Seam over the Keystore and `Cipher` calls so JVM tests can use a fake. */
internal interface SecretCipher {
    /** Throws [java.security.GeneralSecurityException] when the key is unusable. */
    fun encrypt(plain: ByteArray, aad: ByteArray): CipherText

    /**
     * Throws [java.security.GeneralSecurityException] or [java.security.ProviderException] when the key
     * cannot decrypt the data.
     */
    fun decrypt(cipherText: CipherText, aad: ByteArray): ByteArray
}
