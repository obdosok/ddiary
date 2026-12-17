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
        val violations = EditionManifestCheck.violations(manifest.readText())
        assertEquals(emptyList(), violations, "Manifest ${manifest.path} violated app-store rules:\n$violations")
    }

    @Test
    fun flagsAnyDeclaredPermissionOtherThanLoopbackInternet() {
        val manifest = validManifest(permission = "android.permission.BLUETOOTH_SCAN")
        val violations = EditionManifestCheck.violations(manifest)
        assertTrue(violations.any { "permission" in it && "BLUETOOTH_SCAN" in it }, "Got: $violations")
    }

    @Test
    fun allowsInternetPermissionForTheLoopbackCompanionSource() {
        val violations = EditionManifestCheck.violations(validManifest(permission = "android.permission.INTERNET"))
        assertEquals(emptyList(), violations)
    }

    @Test
    fun flagsASecondExportedComponent() {
        val violations = EditionManifestCheck.violations(
            validManifest(extraExported = """<service android:name=".SyncService" android:exported="true" />"""),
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
        )
        assertTrue(exportedAlias.any { "Alias" in it }, "Got: $exportedAlias")
    }

    @Test
    fun flagsCleartextTraffic() {
        val violations = EditionManifestCheck.violations(validManifest(cleartext = true))
        assertTrue(violations.any { "cleartext" in it }, "Got: $violations")
    }

    @Test
    fun flagsEnabledAutoBackup() {
        val violations = EditionManifestCheck.violations(validManifest(allowBackup = true))
        assertTrue(violations.any { "allowBackup" in it }, "Got: $violations")
    }

    @Test
    fun flagsMissingAutoBackupAttributeBecauseThePlatformDefaultIsTrue() {
        val violations = EditionManifestCheck.violations(validManifest(allowBackup = null))
        assertTrue(violations.any { "allowBackup" in it }, "Got: $violations")
    }

    @Test
    fun allowsCleartextFalseAndOneExportedLauncher() {
        assertEquals(emptyList(), EditionManifestCheck.violations(validManifest(cleartext = false)))
    }

    private fun manifestFile(): File {
        val candidates = listOf(
            File("../app-store/src/main/AndroidManifest.xml"),
            File("app-store/src/main/AndroidManifest.xml"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate the :app-store AndroidManifest.xml from ${File(".").absolutePath}")
    }

    private fun validManifest(
        permission: String? = null,
        extraExported: String? = null,
        cleartext: Boolean = false,
        allowBackup: Boolean? = false,
    ): String = buildString {
        append("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">""")
        if (permission != null) {
            append("""<uses-permission android:name="$permission" />""")
        }
        append("""<application""")
        if (allowBackup != null) {
            append(""" android:allowBackup="$allowBackup"""")
        }
        append(""" android:usesCleartextTraffic="$cleartext">""")
        append("""<activity android:name=".MainActivity" android:exported="true">""")
        append("""<intent-filter>""")
        append("""<action android:name="android.intent.action.MAIN" />""")
        append("""<category android:name="android.intent.category.LAUNCHER" />""")
        append("""</intent-filter>""")
        append("""</activity>""")
        if (extraExported != null) {
            append(extraExported)
        }
        append("""</application>""")
        append("""</manifest>""")
    }
}

internal object EditionManifestCheck {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val MAIN_ACTION = "android.intent.action.MAIN"
    private const val LAUNCHER_CATEGORY = "android.intent.category.LAUNCHER"

    fun violations(manifestXml: String): List<String> {
        val root = parse(manifestXml)
        return buildList {
            addAll(permissionViolations(root))
            addAll(exportViolations(root))
            addAll(cleartextViolations(root))
            addAll(backupViolations(root))
        }
    }

    private fun permissionViolations(root: Element): List<String> =
        listOf("uses-permission", "uses-permission-sdk-23").flatMap { tag ->
            root.getElementsByTagName(tag).asElements()
                .map { element -> element.getAttributeNS(ANDROID_NS, "name") }
                .filterNot { it == "android.permission.INTERNET" }
                .map { name ->
                    "Manifest declares permission '$name' ($tag)."
                }
        }

    private fun exportViolations(root: Element): List<String> {
        val componentTags = listOf("activity", "activity-alias", "service", "receiver", "provider")
        val exported = componentTags.flatMap { tag ->
            root.getElementsByTagName(tag).asElements().filter { element ->
                element.getAttributeNS(ANDROID_NS, "exported") == "true"
            }
        }
        val launcherTags = listOf("activity", "activity-alias")
        val exportedLaunchers = exported.filter { it.tagName in launcherTags && it.isLauncher() }
        return buildList {
            exported.filterNot { it in exportedLaunchers }.forEach { element ->
                add(
                    "Component '${element.getAttributeNS(ANDROID_NS, "name")}' (${element.tagName}) is exported " +
                        "but is not the launcher activity.",
                )
            }
            when (exportedLaunchers.size) {
                0 -> add("The launcher activity must be exported.")
                1 -> Unit
                else -> add(
                    "Exactly one launcher activity may be exported; found ${exportedLaunchers.size}: " +
                        exportedLaunchers.joinToString { it.getAttributeNS(ANDROID_NS, "name") } + ".",
                )
            }
        }
    }

    private fun cleartextViolations(root: Element): List<String> {
        val application = root.getElementsByTagName("application").item(0) as? Element ?: return emptyList()
        return if (application.getAttributeNS(ANDROID_NS, "usesCleartextTraffic") == "true") {
            listOf("Manifest enables cleartext traffic (android:usesCleartextTraffic=\"true\").")
        } else {
            emptyList()
        }
    }

    private fun backupViolations(root: Element): List<String> {
        val application = root.getElementsByTagName("application").item(0) as? Element ?: return emptyList()
        return if (application.getAttributeNS(ANDROID_NS, "allowBackup") != "false") {
            listOf("Manifest must set android:allowBackup=\"false\" (journal D95); the platform default is true.")
        } else {
            emptyList()
        }
    }

    private fun Element.isLauncher(): Boolean {
        val intentFilters = getElementsByTagName("intent-filter").asElements()
        return intentFilters.any { filter ->
            val actions = filter.getElementsByTagName("action").asElements()
                .map { it.getAttributeNS(ANDROID_NS, "name") }
            val categories = filter.getElementsByTagName("category").asElements()
                .map { it.getAttributeNS(ANDROID_NS, "name") }
            MAIN_ACTION in actions && LAUNCHER_CATEGORY in categories
        }
    }

    private fun org.w3c.dom.NodeList.asElements(): List<Element> =
        (0 until length).mapNotNull { item(it) as? Element }

    private fun parse(xml: String): Element {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        return factory.newDocumentBuilder().parse(xml.byteInputStream()).documentElement
    }
}
