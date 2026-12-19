package com.ddiary.cgmdirect

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** The runtime permission check for the BLE job ([Libre2StreamJob] starts only with it). */
object AndroidBluetooth {
    /** `BLUETOOTH_CONNECT` exists from Android 12; earlier releases grant Bluetooth at install. */
    fun canConnect(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
}
