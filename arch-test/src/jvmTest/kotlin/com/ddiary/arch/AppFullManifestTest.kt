package com.ddiary.arch

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Enforces the manifest rules of `app-full/AGENTS.md` and ADR 0002 (T11.27). */
class AppFullManifestTest {
    @Test
    fun shippedManifestPassesAllRules() {
        val manifest = manifestFile()
        val violations = EditionManifestCheck.violations(manifest.readText(), Edition.FULL)
        assertEquals(emptyList(), violations, "Manifest ${manifest.path} violated app-full rules:\n$violations")
    }

    @Test
    fun allowsEveryPermissionOfTheFullList() {
        (
            COMMON_PERMISSIONS + "android.permission.USE_EXACT_ALARM" + "android.permission.BLUETOOTH_CONNECT" +
                "android.permission.BLUETOOTH" + "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE"
            ).forEach { permission ->
            val violations = EditionManifestCheck.violations(validManifest(permission = permission), Edition.FULL)
            assertEquals(emptyList(), violations, permission)
        }
    }

    @Test
    fun flagsScheduleExactAlarmAndBluetoothScanInFull() {
        listOf("android.permission.SCHEDULE_EXACT_ALARM", "android.permission.BLUETOOTH_SCAN").forEach { permission ->
            val violations = EditionManifestCheck.violations(validManifest(permission = permission), Edition.FULL)
            assertTrue(violations.any { permission in it }, "Got: $violations")
        }
    }

    @Test
    fun allowsConnectedDeviceServiceAndWidgetReceiver() {
        val extra = widgetReceiver() + service(type = "connectedDevice|specialUse")
        assertEquals(emptyList(), EditionManifestCheck.violations(validManifest(extraExported = extra), Edition.FULL))
    }

    @Test
    fun stillFlagsExportedOrUntypedServicesAndBadWidgetReceivers() {
        listOf(
            service(exported = "true"),
            service(type = null),
            widgetReceiver(provider = false),
            widgetReceiver(actions = listOf("android.intent.action.BOOT_COMPLETED")),
        ).forEach { extra ->
            val violations = EditionManifestCheck.violations(validManifest(extraExported = extra), Edition.FULL)
            assertTrue(violations.isNotEmpty(), "Expected violations for $extra")
        }
    }

    private fun manifestFile(): File {
        val candidates = listOf(
            File("../app-full/src/main/AndroidManifest.xml"),
            File("app-full/src/main/AndroidManifest.xml"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate the :app-full AndroidManifest.xml from ${File(".").absolutePath}")
    }
}
