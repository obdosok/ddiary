package com.ddiary.platform.keystore

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import java.security.GeneralSecurityException

internal class FakeClock : Clock {
    override fun nowUtcEpochMs(): Long = 1_000L

    override fun currentUtcOffsetSeconds(): Int = 0
}

internal class FakeIdGenerator : IdGenerator {
    private var next = 1

    override fun nextId(): String = "trace-${next++}"
}

internal class FakeLogger : Logger {
    val records = mutableListOf<LogRecord>()

    override fun log(record: LogRecord) {
        records += record
    }
}

/** Reversible stand-in: XOR with a key byte; fails like a reset Keystore when [broken]. */
internal class FakeCipher : SecretCipher {
    var broken = false
    var failure: Throwable? = null

    override fun encrypt(plain: ByteArray, aad: ByteArray): CipherText {
        failure?.let { throw it }
        return CipherText(byteArrayOf(1, 2, 3), plain.map { (it.toInt() xor KEY).toByte() }.toByteArray() + aad)
    }

    override fun decrypt(cipherText: CipherText, aad: ByteArray): ByteArray {
        if (broken) throw GeneralSecurityException("key gone")
        val body = cipherText.bytes
        if (!body.copyOfRange(body.size - aad.size, body.size).contentEquals(aad)) {
            throw GeneralSecurityException("aad mismatch")
        }
        return body.copyOfRange(0, body.size - aad.size).map { (it.toInt() xor KEY).toByte() }.toByteArray()
    }

    private companion object {
        const val KEY = 0x5A
    }
}
