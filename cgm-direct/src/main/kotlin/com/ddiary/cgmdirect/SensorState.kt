package com.ddiary.cgmdirect

private const val CODE_NOT_STARTED = 0x01
private const val CODE_WARM_UP = 0x02
private const val CODE_ACTIVE = 0x03
private const val CODE_EXPIRED = 0x04
private const val CODE_SHUT_DOWN = 0x05
private const val CODE_FAILED = 0x06

/** Sensor state byte of the decrypted FRAM image (spec 0008 item 6). */
enum class SensorState {
    NotStarted,
    WarmUp,
    Active,
    Expired,
    ShutDown,
    Failed,
    Unknown,
    ;

    companion object {
        fun fromByte(value: Byte): SensorState = when (value.toUnsigned()) {
            CODE_NOT_STARTED -> NotStarted
            CODE_WARM_UP -> WarmUp
            CODE_ACTIVE -> Active
            CODE_EXPIRED -> Expired
            CODE_SHUT_DOWN -> ShutDown
            CODE_FAILED -> Failed
            else -> Unknown
        }
    }
}
