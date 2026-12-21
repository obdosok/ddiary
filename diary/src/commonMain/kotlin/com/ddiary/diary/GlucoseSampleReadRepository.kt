package com.ddiary.diary

/**
 * One-shot slim read for period analytics, split from [GlucoseRepository] by responsibility
 * (docs/specs/0004-diary.md, period sample read). It returns standard-visible, non-manual readings
 * (no `IMPLAUSIBLE`, no soft-deleted rows) in the half-open window `[fromUtcEpochMs, toUtcEpochMs)` as
 * [GlucoseSample]s ordered by event time then id.
 */
interface GlucoseSampleReadRepository {
    suspend fun readAutomaticSamplesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): List<GlucoseSample>
}
