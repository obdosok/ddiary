package com.ddiary.cgmdirect

/** Why an OOP2 reply was dropped (ADR 0011 Section 4); [code] is the only thing logged. */
enum class ReplyRejection(val code: String, val isContent: Boolean) {
    NoPendingRequest("cgm_direct.reply_no_pending", false),
    WrongRequestId("cgm_direct.reply_wrong_pid", false),
    MalformedReply("cgm_direct.reply_malformed", false),
    WrongLength("cgm_direct.reply_wrong_length", true),
    BadCrc("cgm_direct.reply_bad_crc", true),
    WrongTimestamp("cgm_direct.reply_timestamp", false),
    SensorTimeMismatch("cgm_direct.reply_sensor_time", true),
    ImplausibleValue("cgm_direct.reply_implausible", true),
}
