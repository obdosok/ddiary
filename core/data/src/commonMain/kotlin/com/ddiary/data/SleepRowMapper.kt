package com.ddiary.data

import com.ddiary.data.db.SelectSessionsWithStagesOverlapping
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSession
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan

/**
 * Groups the joined rows (ordered by session, then stage start) into sessions. A stored stage code this
 * build does not know is shown as [SleepStage.UNKNOWN].
 */
internal fun List<SelectSessionsWithStagesOverlapping>.toSessions(): List<SleepSession> =
    groupBy { it.id }.values.map { rows ->
        val first = rows.first()
        SleepSession(
            id = first.id,
            start = EventTime(first.timestamp_utc_ms, first.utc_offset_sec.toInt()),
            endUtcMs = first.end_utc_ms,
            stages = rows.mapNotNull { row ->
                row.stage?.let { code ->
                    SleepStageSpan(
                        stage = SleepStage.fromCode(code) ?: SleepStage.UNKNOWN,
                        startUtcMs = checkNotNull(row.stage_start_utc_ms),
                        endUtcMs = checkNotNull(row.stage_end_utc_ms),
                    )
                }
            },
            source = SourceId(first.source),
            externalId = first.external_id,
        )
    }
