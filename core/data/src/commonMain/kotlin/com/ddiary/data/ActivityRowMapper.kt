package com.ddiary.data

import com.ddiary.data.db.Activity_sample
import com.ddiary.data.db.Activity_session
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType

/** A stored type code this build does not know is shown as [ActivityType.OTHER], an unknown intensity as none. */
internal fun Activity_session.toSession(): ActivitySession = ActivitySession(
    id = id,
    start = EventTime(timestamp_utc_ms, utc_offset_sec.toInt()),
    endUtcMs = end_utc_ms,
    type = ActivityType.fromCode(type) ?: ActivityType.OTHER,
    intensity = intensity?.let(ActivityIntensity::fromCode),
    note = note,
    source = SourceId(source),
    externalId = external_id,
)

/** The metric CHECK keeps unknown codes out; a row from a newer build is skipped rather than crashing the read. */
internal fun Activity_sample.toSampleOrNull(): ActivitySample? {
    val knownMetric = ActivityMetric.fromCode(metric) ?: return null
    return ActivitySample(
        metric = knownMetric,
        minuteStart = EventTime(timestamp_utc_ms, utc_offset_sec.toInt()),
        value = value_,
        source = SourceId(source),
        sourceChannel = source_channel,
    )
}
