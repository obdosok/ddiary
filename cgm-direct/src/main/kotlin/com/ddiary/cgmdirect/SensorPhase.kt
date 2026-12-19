package com.ddiary.cgmdirect

/** Lifecycle phase of a sensor session, derived from the FRAM state, age and family (spec 0008 item 19). */
enum class SensorPhase {
    NotStarted,
    WarmUp,
    Active,
    EndingSoon,
    Expired,
    Failed,
    Unknown,
    ;

    /** Readings are emitted only while the sensor is in a phase that produces them (spec 0008 item 19). */
    val emitsReadings: Boolean
        get() = this == Active || this == EndingSoon
}
