package com.ddiary.cgmdirect

enum class RefusalReason {
    UnsupportedSensor,
    NotStarted,
    SensorFailed,
    TagReadFailed,
    CorruptImage,
    Oop2Unavailable,
    Oop2Refused,
    Oop2SignatureChanged,
    Timeout,
    Busy,
    StorageFailed,
}
