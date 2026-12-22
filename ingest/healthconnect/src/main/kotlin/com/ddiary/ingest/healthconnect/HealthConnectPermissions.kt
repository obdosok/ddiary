package com.ddiary.ingest.healthconnect

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord

/** The read permissions the activity sync needs; no write, history or background permission (D355). */
object HealthConnectPermissions {
    val required: Set<String> = setOf(
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
    )

    /** Read permission of the sleep source (D356); kept apart so the activity set is unchanged. */
    val sleepRequired: Set<String> = setOf(HealthPermission.getReadPermission(SleepSessionRecord::class))
}
