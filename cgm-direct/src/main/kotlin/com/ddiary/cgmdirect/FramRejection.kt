package com.ddiary.cgmdirect

/** Why a decrypted image was rejected. */
sealed interface FramRejection {
    data class WrongLength(val size: Int) : FramRejection

    data class BadCrc(val region: FramRegion) : FramRejection

    data class BadRingIndex(val ring: FramRing, val index: Int) : FramRejection
}
