package com.ddiary.ingest.healthconnect

import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import java.time.ZoneOffset

internal fun ZoneOffset?.offsetSeconds(): Int = this?.totalSeconds ?: 0

internal fun ExerciseSessionRecord.toHcSession() = HcSession(
    id = metadata.id,
    startMs = startTime.toEpochMilli(),
    startOffsetSeconds = startZoneOffset.offsetSeconds(),
    endMs = endTime.toEpochMilli(),
    exerciseType = exerciseType,
    title = title,
    notes = notes,
)

internal fun Record.toHcSpan(): HcSpan = when (this) {
    is HeartRateRecord -> HcSpan(startTime.toEpochMilli(), endTime.toEpochMilli())
    is StepsRecord -> HcSpan(startTime.toEpochMilli(), endTime.toEpochMilli())
    else -> error("unexpected record type")
}

internal fun SleepSessionRecord.toHcSleepSession() = HcSleepSession(
    id = metadata.id,
    startMs = startTime.toEpochMilli(),
    startOffsetSeconds = startZoneOffset.offsetSeconds(),
    endMs = endTime.toEpochMilli(),
    stages = stages.map { HcSleepStage(it.startTime.toEpochMilli(), it.endTime.toEpochMilli(), it.stage) },
)
