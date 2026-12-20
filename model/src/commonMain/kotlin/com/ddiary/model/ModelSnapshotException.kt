package com.ddiary.model

/** A snapshot could not be built because a read failed; the cause is logged once and not carried (spec 0011). */
class ModelSnapshotException(val reason: Reason) : Exception(reason.name) {
    enum class Reason { DIARY_READ_FAILED, PROFILE_READ_FAILED }
}
