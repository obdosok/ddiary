package com.ddiary.ingest.healthconnect

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController

/** Availability, permission state and system screens of the Health Connect app; reads nothing else. */
class HealthConnectSystem(private val context: Context) {
    enum class Status { Available, UpdateRequired, Unavailable }

    fun status(): Status = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> Status.Available
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.UpdateRequired
        else -> Status.Unavailable
    }

    suspend fun hasPermissions(): Boolean = granted().containsAll(HealthConnectPermissions.required)

    suspend fun hasSleepPermission(): Boolean = granted().containsAll(HealthConnectPermissions.sleepRequired)

    private suspend fun granted(): Set<String> =
        HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()

    /** Opens the Health Connect page of the store (Install and Update); false when no store app exists. */
    fun openStorePage(): Boolean = listOf(PLAY_MARKET_URI, PLAY_WEB_URI).any { uri ->
        start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
    }

    /** Opens the Health Connect settings, where the user can grant a permission the dialog no longer asks for. */
    fun openSettings(): Boolean = start(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS))

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    companion object {
        const val PACKAGE = "com.google.android.apps.healthdata"
        private const val PLAY_MARKET_URI = "market://details?id=$PACKAGE"
        private const val PLAY_WEB_URI = "https://play.google.com/store/apps/details?id=$PACKAGE"

        fun permissionContract(): ActivityResultContract<Set<String>, Set<String>> =
            PermissionController.createRequestPermissionResultContract()
    }
}
