package com.ddiary.ingest.localevents

import com.ddiary.common.LocalOffsetResolver

internal const val TEST_SOURCE_ID = "00000000-0000-4000-8000-000000000001"

internal fun pageJson(
    nextAfter: Long,
    hasMore: Boolean = false,
    events: List<String> = emptyList(),
    sourceId: String? = TEST_SOURCE_ID,
    version: Int = 1,
): String {
    val sourceIdField = if (sourceId == null) "" else """"source_id":"$sourceId","""
    val joinedEvents = events.joinToString(",")
    return """{"version":$version,$sourceIdField"next_after":$nextAfter,""" +
        """"has_more":$hasMore,"events":[$joinedEvents]}"""
}

internal class RecordingOffsetResolver(
    private val offsetSeconds: Int = 3600,
) : LocalOffsetResolver {
    val requestedInstants = mutableListOf<Long>()

    override fun offsetSecondsAt(utcEpochMs: Long): Int {
        requestedInstants += utcEpochMs
        return offsetSeconds
    }
}
