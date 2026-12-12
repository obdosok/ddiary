package com.ddiary.domain

/** Provenance of a record; [value] is persisted (see docs/specs/0001-core-domain.md). */
data class SourceId(val value: String) {
    init {
        require(value.isNotBlank() && value == value.trim()) {
            "Source id must be non-blank and trimmed"
        }
    }

    companion object {
        val MANUAL = SourceId("manual")
        val LOCAL_COMPANION = SourceId("local_companion")
        val HEALTH_CONNECT = SourceId("health_connect")
        val NIGHTSCOUT = SourceId("nightscout")
        val XDRIP = SourceId("xdrip")
        val NFC_PEN = SourceId("nfc")
        val CGM_DIRECT = SourceId("cgm_direct")
    }
}
