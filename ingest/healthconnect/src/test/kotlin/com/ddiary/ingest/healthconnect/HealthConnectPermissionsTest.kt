package com.ddiary.ingest.healthconnect

import kotlin.test.Test
import kotlin.test.assertEquals

class HealthConnectPermissionsTest {
    @Test
    fun requiresExactlyTheThreeReadPermissions() {
        assertEquals(
            setOf(
                "android.permission.health.READ_HEART_RATE",
                "android.permission.health.READ_STEPS",
                "android.permission.health.READ_EXERCISE",
            ),
            HealthConnectPermissions.required,
        )
    }

    @Test
    fun sleepSourceNeedsOnlyReadSleep() {
        assertEquals(setOf("android.permission.health.READ_SLEEP"), HealthConnectPermissions.sleepRequired)
    }
}
