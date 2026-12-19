package com.ddiary.arch

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

internal enum class Edition { STORE, FULL }

internal object EditionManifestCheck {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val MAIN_ACTION = "android.intent.action.MAIN"
    private const val LAUNCHER_CATEGORY = "android.intent.category.LAUNCHER"
    private const val WIDGET_UPDATE_ACTION = "android.appwidget.action.APPWIDGET_UPDATE"
    private const val WIDGET_PROVIDER_META = "android.appwidget.provider"
    private const val SPECIAL_USE = "specialUse"

    private val commonPermissions = setOf(
        "android.permission.INTERNET",
        "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
        "android.permission.RECEIVE_BOOT_COMPLETED",
        "android.permission.WAKE_LOCK",
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.NFC",
    )

    // Direct Libre 2 (ADR 0011 Section 6); BLUETOOTH is install-time and capped at API 30 by the manifest.
    private val FULL_ONLY_PERMISSIONS = setOf(
        "android.permission.USE_EXACT_ALARM",
        "android.permission.BLUETOOTH_CONNECT",
        "android.permission.BLUETOOTH",
        "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
    )

    private fun allowedPermissions(edition: Edition): Set<String> = commonPermissions + when (edition) {
        Edition.STORE -> setOf("android.permission.SCHEDULE_EXACT_ALARM")
        Edition.FULL -> FULL_ONLY_PERMISSIONS
    }

    fun violations(manifestXml: String, edition: Edition): List<String> {
        val root = parse(manifestXml)
        return buildList {
            addAll(permissionViolations(root, edition))
            addAll(exportViolations(root))
            addAll(serviceViolations(root, edition))
            addAll(cleartextViolations(root))
            addAll(backupViolations(root))
        }
    }

    private fun permissionViolations(root: Element, edition: Edition): List<String> {
        val allowed = allowedPermissions(edition)
        return listOf("uses-permission", "uses-permission-sdk-23").flatMap { tag ->
            root.getElementsByTagName(tag).asElements()
                .map { element -> element.getAttributeNS(ANDROID_NS, "name") }
                .filterNot { it in allowed }
                .map { name -> "Manifest declares permission '$name' ($tag)." }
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
        val widgetReceivers = exported.filter { it.tagName == "receiver" && it !in exportedLaunchers }
        return buildList {
            exported.filterNot { it in exportedLaunchers || it in widgetReceivers }.forEach { element ->
                add(
                    "Component '${element.name()}' (${element.tagName}) is exported " +
                        "but is not the launcher activity.",
                )
            }
            widgetReceivers.forEach { receiver ->
                if (!receiver.isWidgetReceiver()) {
                    add(
                        "Exported receiver '${receiver.name()}' is not an app-widget receiver: its only intent " +
                            "filter must be $WIDGET_UPDATE_ACTION and it needs $WIDGET_PROVIDER_META meta-data.",
                    )
                }
            }
            if (widgetReceivers.size > 1) {
                add(
                    "At most one app-widget receiver may be exported; found ${widgetReceivers.size}: " +
                        widgetReceivers.joinToString { it.name() } + ".",
                )
            }
            when (exportedLaunchers.size) {
                0 -> add("The launcher activity must be exported.")
                1 -> Unit
                else -> add(
                    "Exactly one launcher activity may be exported; found ${exportedLaunchers.size}: " +
                        exportedLaunchers.joinToString { it.name() } + ".",
                )
            }
        }
    }

    private fun serviceViolations(root: Element, edition: Edition): List<String> =
        root.getElementsByTagName("service").asElements().flatMap { service ->
            val name = service.name()
            val types = service.getAttributeNS(ANDROID_NS, "foregroundServiceType")
                .split('|').map { it.trim() }.filter { it.isNotEmpty() }
            buildList {
                if (service.getAttributeNS(ANDROID_NS, "exported") != "false") {
                    add("Service '$name' must declare android:exported=\"false\".")
                }
                if (types.isEmpty()) {
                    add("Service '$name' must declare android:foregroundServiceType.")
                } else if (edition == Edition.STORE && types.any { it != SPECIAL_USE }) {
                    add(
                        "Service '$name' uses foregroundServiceType '${types.joinToString("|")}'; " +
                            "store allows only $SPECIAL_USE.",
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

    private fun Element.name(): String = getAttributeNS(ANDROID_NS, "name")

    private fun Element.isLauncher(): Boolean {
        val intentFilters = getElementsByTagName("intent-filter").asElements()
        return intentFilters.any { filter ->
            val actions = filter.getElementsByTagName("action").asElements().map { it.name() }
            val categories = filter.getElementsByTagName("category").asElements().map { it.name() }
            MAIN_ACTION in actions && LAUNCHER_CATEGORY in categories
        }
    }

    private fun Element.isWidgetReceiver(): Boolean {
        val filters = getElementsByTagName("intent-filter").asElements()
        val onlyUpdate = filters.size == 1 &&
            filters.single().getElementsByTagName("action").asElements().map { it.name() } ==
            listOf(WIDGET_UPDATE_ACTION) &&
            filters.single().getElementsByTagName("category").length == 0 &&
            filters.single().getElementsByTagName("data").length == 0
        val hasProvider = getElementsByTagName("meta-data").asElements().any { it.name() == WIDGET_PROVIDER_META }
        return onlyUpdate && hasProvider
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
