package com.ddiary.platform.background

internal fun interface WakeLockSource {
    fun acquire(tag: String, timeoutMs: Long): WakeLockHandle
}
