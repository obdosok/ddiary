package com.ddiary.arch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Health Connect additions of the manifest check (D355, D356), identical in both editions. */
class HealthConnectManifestRulesTest {
    private val editions = listOf(Edition.STORE, Edition.FULL)

    private fun violations(edition: Edition, manifest: String) = EditionManifestCheck.violations(manifest, edition)

    @Test
    fun allowsTheFourReadPermissions() {
        editions.forEach { edition ->
            HEALTH_CONNECT_PERMISSIONS.forEach { permission ->
                assertEquals(emptyList(), violations(edition, validManifest(permission = permission)), permission)
            }
        }
    }

    @Test
    fun flagsHistoryBackgroundAndWritePermissions() {
        val rejected = listOf(
            "android.permission.health.READ_HEALTH_DATA_HISTORY",
            "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND",
            "android.permission.health.WRITE_STEPS",
            "android.permission.health.WRITE_SLEEP",
            "android.permission.health.READ_HEART_RATE_VARIABILITY",
            "android.permission.health.READ_WEIGHT",
        )
        editions.forEach { edition ->
            rejected.forEach { permission ->
                val found = violations(edition, validManifest(permission = permission))
                assertTrue(found.any { permission in it }, "Got: $found")
            }
        }
    }

    @Test
    fun allowsOneRationaleActivityAndOneUsageAlias() {
        editions.forEach { edition ->
            val manifest = validManifest(extraExported = rationaleActivity() + usageAlias())
            assertEquals(emptyList(), violations(edition, manifest))
        }
    }

    @Test
    fun flagsASecondRationaleActivityOrASecondUsageAlias() {
        editions.forEach { edition ->
            val secondRationale = violations(
                edition,
                validManifest(extraExported = rationaleActivity() + rationaleActivity(name = ".OtherRationale")),
            )
            assertTrue(
                secondRationale.any { "At most one exported permissions-rationale" in it },
                "Got: $secondRationale",
            )
            val secondAlias = violations(
                edition,
                validManifest(extraExported = usageAlias() + usageAlias(name = "OtherAlias")),
            )
            assertTrue(secondAlias.any { "At most one exported permission-usage alias" in it }, "Got: $secondAlias")
        }
    }

    @Test
    fun flagsARationaleActivityWithAnotherActionOrCategory() {
        val bad = listOf(
            rationaleActivity(actions = listOf("android.intent.action.VIEW")),
            rationaleActivity(actions = listOf(RATIONALE_ACTION, "android.intent.action.VIEW")),
            rationaleActivity(categories = listOf("android.intent.category.DEFAULT")),
        )
        editions.forEach { edition ->
            bad.forEach { extra ->
                val found = violations(edition, validManifest(extraExported = extra))
                assertTrue(found.any { "HealthConnectRationaleActivity" in it }, "Got: $found for $extra")
            }
        }
    }

    @Test
    fun flagsAUsageAliasWithoutThePermissionOrWithAnotherActionOrCategory() {
        val bad = listOf(
            usageAlias(permission = null),
            usageAlias(permission = "android.permission.INTERNET"),
            usageAlias(actions = listOf("android.intent.action.VIEW")),
            usageAlias(actions = listOf(USAGE_ACTION, "android.intent.action.VIEW")),
            usageAlias(categories = emptyList()),
            usageAlias(categories = listOf(USAGE_CATEGORY, "android.intent.category.DEFAULT")),
        )
        editions.forEach { edition ->
            bad.forEach { extra ->
                val found = violations(edition, validManifest(extraExported = extra))
                assertTrue(found.any { "ViewPermissionUsageActivity" in it }, "Got: $found for $extra")
            }
        }
    }

    @Test
    fun flagsAnAliasThatLooksLikeTheRationaleActivityAndViceVersa() {
        editions.forEach { edition ->
            val activityAsUsage = rationaleActivity(actions = listOf(USAGE_ACTION), categories = listOf(USAGE_CATEGORY))
            val found = violations(edition, validManifest(extraExported = activityAsUsage))
            assertTrue(found.any { "HealthConnectRationaleActivity" in it }, "Got: $found")
        }
    }

    @Test
    fun stillFlagsAnyOtherExportedComponent() {
        editions.forEach { edition ->
            val extra = rationaleActivity() + usageAlias() +
                """<activity android:name=".Other" android:exported="true" />"""
            val found = violations(edition, validManifest(extraExported = extra))
            assertTrue(found.any { ".Other" in it && "exported" in it }, "Got: $found")
        }
    }
}
