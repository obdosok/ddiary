package com.ddiary.arch

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

/** Enforces the manifest rules of `app-store/AGENTS.md` and ADR 0002 (T11.7). */
class AppStoreManifestTest {
    @Test
    fun shippedManifestPassesAllRules() {
        val manifest = manifestFile()
        val violations = EditionManifestCheck.violations(manifest.readText(), Edition.STORE)
        assertEquals(emptyList(), violations, "Manifest ${manifest.path} violated app-store rules:\n$violations")
    }

    @Test
    fun flagsAnyDeclaredPermissionOtherThanLoopbackInternet() {
        val manifest = validManifest(permission = "android.permission.BLUETOOTH_SCAN")
        val violations = EditionManifestCheck.violations(manifest, Edition.STORE)
        assertTrue(violations.any { "permission" in it && "BLUETOOTH_SCAN" in it }, "Got: $violations")
    }

    @Test
    fun allowsInternetPermissionForTheLoopbackCompanionSource() {
        val manifest = validManifest(permission = "android.permission.INTERNET")
        val violations = EditionManifestCheck.violations(manifest, Edition.STORE)
        assertEquals(emptyList(), violations)
    }

    @Test
    fun flagsASecondExportedComponent() {
        val violations = EditionManifestCheck.violations(
            validManifest(extraExported = """<service android:name=".SyncService" android:exported="true" />"""),
            Edition.STORE,
        )
        assertTrue(violations.any { "SyncService" in it && "exported" in it }, "Got: $violations")
    }

    @Test
    fun flagsASecondExportedLauncherOrAlias() {
        val secondLauncher = EditionManifestCheck.violations(
            validManifest(
                extraExported = """<activity android:name=".OtherLauncher" android:exported="true">""" +
                    """<intent-filter>""" +
                    """<action android:name="android.intent.action.MAIN" />""" +
                    """<category android:name="android.intent.category.LAUNCHER" />""" +
                    """</intent-filter></activity>""",
            ),
            Edition.STORE,
        )
        assertTrue(secondLauncher.any { "Exactly one launcher" in it }, "Got: $secondLauncher")

        val exportedAlias = EditionManifestCheck.violations(
            validManifest(
                extraExported = """<activity-alias android:name=".Alias" android:exported="true" """ +
                    """android:targetActivity=".MainActivity">""" +
                    """<intent-filter>""" +
                    """<action android:name="android.intent.action.MAIN" />""" +
                    """<category android:name="android.intent.category.LAUNCHER" />""" +
                    """</intent-filter></activity-alias>""",
            ),
            Edition.STORE,
        )
        assertTrue(exportedAlias.any { "Alias" in it }, "Got: $exportedAlias")
    }

    @Test
    fun flagsCleartextTraffic() {
        val violations = EditionManifestCheck.violations(validManifest(cleartext = true), Edition.STORE)
        assertTrue(violations.any { "cleartext" in it }, "Got: $violations")
    }

    @Test
    fun flagsEnabledAutoBackup() {
        val violations = EditionManifestCheck.violations(validManifest(allowBackup = true), Edition.STORE)
        assertTrue(violations.any { "allowBackup" in it }, "Got: $violations")
    }

    @Test
    fun flagsMissingAutoBackupAttributeBecauseThePlatformDefaultIsTrue() {
        val violations = EditionManifestCheck.violations(validManifest(allowBackup = null), Edition.STORE)
        assertTrue(violations.any { "allowBackup" in it }, "Got: $violations")
    }

    @Test
    fun allowsCleartextFalseAndOneExportedLauncher() {
        assertEquals(emptyList(), EditionManifestCheck.violations(validManifest(cleartext = false), Edition.STORE))
    }

    @Test
    fun storeHasNoDirectCgmManifestPartsOrLevelFProjects() {
        val manifest = manifestFile().readText()
        listOf("connectedDevice", "BLUETOOTH", "bluetooth", "oopalgorithm").forEach { part ->
            assertTrue(part !in manifest, "The store manifest must not mention $part (ADR 0011 Section 6).")
        }
        val build = listOf(File("../app-store/build.gradle.kts"), File("app-store/build.gradle.kts"))
            .first { it.isFile }.readText()
        listOf(":cgm-direct", ":data-f", ":calibration", ":model", ":forecast").forEach { project ->
            assertTrue("project(\"$project\")" !in build, "The store build must not depend on $project.")
        }
    }

    private fun manifestFile(): File {
        val candidates = listOf(
            File("../app-store/src/main/AndroidManifest.xml"),
            File("app-store/src/main/AndroidManifest.xml"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate the :app-store AndroidManifest.xml from ${File(".").absolutePath}")
    }

    @Test
    fun allowsEveryPermissionOfTheStoreList() {
        STORE_PERMISSIONS.forEach { permission ->
            val violations = EditionManifestCheck.violations(validManifest(permission = permission), Edition.STORE)
            assertEquals(emptyList(), violations, permission)
        }
    }

    @Test
    fun flagsUseExactAlarmAndEveryBluetoothPermissionInStore() {
        listOf(
            "android.permission.USE_EXACT_ALARM",
            "android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH",
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
        ).forEach { permission ->
            val violations = EditionManifestCheck.violations(validManifest(permission = permission), Edition.STORE)
            assertTrue(violations.any { permission in it }, "Got: $violations")
        }
    }

    @Test
    fun allowsOneWidgetReceiverAndAForegroundSpecialUseService() {
        val extra = widgetReceiver() + service(type = "specialUse")
        assertEquals(emptyList(), EditionManifestCheck.violations(validManifest(extraExported = extra), Edition.STORE))
    }

    @Test
    fun flagsWidgetReceiverWithAnotherIntentFilterOrWithoutProviderMetaData() {
        val otherAction = widgetReceiver(actions = listOf("android.intent.action.BOOT_COMPLETED"))
        val extraAction = widgetReceiver(actions = listOf(WIDGET_UPDATE, "android.intent.action.BOOT_COMPLETED"))
        val noMeta = widgetReceiver(provider = false)
        listOf(otherAction, extraAction, noMeta).forEach { receiver ->
            val violations = EditionManifestCheck.violations(validManifest(extraExported = receiver), Edition.STORE)
            assertTrue(violations.any { "WidgetReceiver" in it }, "Got: $violations")
        }
    }

    @Test
    fun flagsASecondWidgetReceiver() {
        val extra = widgetReceiver() + widgetReceiver(name = ".OtherWidgetReceiver")
        val violations = EditionManifestCheck.violations(validManifest(extraExported = extra), Edition.STORE)
        assertTrue(violations.any { "At most one app-widget receiver" in it }, "Got: $violations")
    }

    @Test
    fun flagsExportedOrUntypedServicesAndNonSpecialUseTypesInStore() {
        val exported = service(exported = "true", type = "specialUse")
        val missingExported = service(exported = null, type = "specialUse")
        val untyped = service(type = null)
        val connectedDevice = service(type = "connectedDevice")
        val mixed = service(type = "specialUse|connectedDevice")
        listOf(exported, missingExported, untyped, connectedDevice, mixed).forEach { extra ->
            val violations = EditionManifestCheck.violations(validManifest(extraExported = extra), Edition.STORE)
            assertTrue(violations.any { "SyncService" in it }, "Got: $violations for $extra")
        }
    }

    private companion object {
        val STORE_PERMISSIONS = COMMON_PERMISSIONS + "android.permission.SCHEDULE_EXACT_ALARM"
    }
}
