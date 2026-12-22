package com.ddiary.app.full

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.w3c.dom.Element

class NetworkSecurityConfigTest {
    @Test
    fun allowsCleartextOnlyForLoopbackDomains() {
        val root = parse(xmlFile("src/main/res/xml/network_security_config.xml"))

        assertEquals("network-security-config", root.tagName)
        val children = root.childElements()
        assertEquals(listOf("base-config", "domain-config"), children.map { it.tagName })

        val baseConfig = children.first { it.tagName == "base-config" }
        assertEquals("false", baseConfig.getAttribute("cleartextTrafficPermitted"))

        val domainConfig = children.first { it.tagName == "domain-config" }
        assertEquals("true", domainConfig.getAttribute("cleartextTrafficPermitted"))
        val domains = domainConfig.childElements().filter { it.tagName == "domain" }
        assertEquals(2, domainConfig.childElements().size)
        assertEquals(setOf("127.0.0.1", "::1"), domains.map { it.textContent.trim() }.toSet())
        assertTrue(domains.all { it.getAttribute("includeSubdomains") != "true" })
    }

    @Test
    fun manifestReferencesTheConfigAndOnlyTheInternetBackgroundAndDirectCgmPermissions() {
        val manifest = parse(manifestFile("src/main/AndroidManifest.xml"))

        val application = manifest.childElements().first { it.tagName == "application" }
        assertEquals("@xml/network_security_config", application.getAttributeNS(ANDROID_NS, "networkSecurityConfig"))
        assertEquals("false", application.getAttributeNS(ANDROID_NS, "usesCleartextTraffic"))
        val permissions = manifest.childElements()
            .filter { it.tagName == "uses-permission" || it.tagName == "uses-permission-sdk-23" }
            .map { it.getAttributeNS(ANDROID_NS, "name") }
        // Background service permissions (ADR 0009); the edition guard in :arch-test lists the same set.
        val expected = listOf("INTERNET", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE",
            "RECEIVE_BOOT_COMPLETED", "WAKE_LOCK", "POST_NOTIFICATIONS", "USE_EXACT_ALARM",
            "health.READ_HEART_RATE", "health.READ_STEPS", "health.READ_EXERCISE", "health.READ_SLEEP", "NFC",
            "BLUETOOTH_CONNECT", "BLUETOOTH", "FOREGROUND_SERVICE_CONNECTED_DEVICE")
        assertEquals(expected.map { "android.permission.$it" }, permissions)
    }

    private fun xmlFile(relativePath: String): File {
        val candidates = listOf(File(relativePath), File("../app-full/$relativePath"))
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    private fun manifestFile(relativePath: String): File {
        val candidates = listOf(File(relativePath), File("../app-full/$relativePath"))
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    private fun parse(file: File): Element {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.childElements(): List<Element> {
        val list = mutableListOf<Element>()
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element
            if (element != null) list += element
        }
        return list
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
