package com.ddiary.platform.background

import android.content.pm.ServiceInfo

/** Foreground-service types a job can need (ADR 0009 Decision 2). */
enum class ForegroundType(internal val serviceTypeFlag: Int) {
    SPECIAL_USE(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE),
    CONNECTED_DEVICE(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE),
}
