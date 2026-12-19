package com.ddiary.platform.background

import android.content.Context
import android.os.PowerManager

internal class AndroidWakeLockSource(context: Context) : WakeLockSource {
    private val powerManager = context.getSystemService(PowerManager::class.java)

    override fun acquire(tag: String, timeoutMs: Long): WakeLockHandle {
        val lock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ddiary:$tag")
        lock.setReferenceCounted(false)
        lock.acquire(timeoutMs)
        return WakeLockHandle { if (lock.isHeld) lock.release() }
    }
}
