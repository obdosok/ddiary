package com.ddiary.cgmdirect

import java.io.IOException

private const val CODE_SIGNATURE_CHANGED = "cgm_direct.oop2_signature_changed"
private const val CODE_PIN_STORAGE_FAILED = "cgm_direct.oop2_pin_storage_failed"

/** Trust on first use of the OOP2 signing certificate, with change detection (ADR 0011 Section 4). */
class Oop2Pin(
    private val signature: Oop2Signature,
    private val store: Oop2PinStore,
    private val log: CgmLog,
) {
    fun check(): Oop2Trust {
        val current = signature.currentDigest()
        return if (current == null) Oop2Trust.NotInstalled else compare(current)
    }

    /** The explicit user confirmation after a [Oop2Trust.SignatureChanged]; pins the installed digest. */
    fun trustCurrent(): Oop2Trust {
        val current = signature.currentDigest()
        return if (current == null) Oop2Trust.NotInstalled else write(current)
    }

    private fun compare(current: String): Oop2Trust {
        val pinned = try {
            store.pinned()
        } catch (e: IOException) {
            return storageFailed(e)
        }
        return when {
            pinned == null -> write(current)
            pinned == current -> Oop2Trust.Trusted
            else -> {
                log.event(CODE_SIGNATURE_CHANGED)
                Oop2Trust.SignatureChanged(pinned, current)
            }
        }
    }

    private fun write(digest: String): Oop2Trust = try {
        store.pin(digest)
        Oop2Trust.Trusted
    } catch (e: IOException) {
        storageFailed(e)
    }

    private fun storageFailed(error: IOException): Oop2Trust {
        log.event(CODE_PIN_STORAGE_FAILED, error = error)
        return Oop2Trust.StorageFailed
    }
}
