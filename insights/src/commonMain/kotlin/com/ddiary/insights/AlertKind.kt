package com.ddiary.insights

/** Kind of glucose alert; [code] is the stable key the app renders text for (ADR 0004). */
enum class AlertKind(val code: String) {
    LOW("alert.low"),
    HIGH("alert.high"),
    NO_DATA("alert.no_data"),
}
