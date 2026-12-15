package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/**
 * Observes the pinned basal reminder (UI spec 0005; docs/specs/0004-diary.md). Each scheduled dose
 * has a window opening 1 hour before its local time and ending when the next window opens; the
 * reminder is emitted while the current window has no qualifying logged basal dose. [refresh]
 * re-emits against the current [Clock].
 */
class BasalReminderUseCase(
    private val scheduleRepository: BasalScheduleRepository,
    private val insulinRepository: InsulinRepository,
    private val clock: Clock,
    private val offsetResolver: LocalOffsetResolver,
) {
    operator fun invoke(refresh: Flow<Long> = flowOf(0L)): Flow<BasalReminder?> {
        val fromUtcEpochMs = clock.nowUtcEpochMs() - DOSE_LOOKBACK_MS
        return combine(
            scheduleRepository.observeSchedule(),
            insulinRepository.observeDosesFrom(fromUtcEpochMs),
            refresh,
        ) { schedule, doses, _ ->
            evaluate(schedule, doses, clock.nowUtcEpochMs())
        }
    }

    private fun evaluate(
        schedule: BasalSchedule?,
        doses: List<InsulinRecord>,
        nowUtcEpochMs: Long,
    ): BasalReminder? = if (schedule == null) {
        null
    } else {
        val windows = scheduleWindows(schedule, nowUtcEpochMs)
        val current = windows.lastOrNull { it.openUtcEpochMs <= nowUtcEpochMs }
        val nextOpening = windows.firstOrNull { it.openUtcEpochMs > nowUtcEpochMs }
        if (current == null || nextOpening == null) {
            null
        } else if (doses.any { it.qualifiesForWindow(current.openUtcEpochMs, nextOpening.openUtcEpochMs) }) {
            null
        } else {
            BasalReminder(
                scheduledAt = current.scheduledAt,
                localMinuteOfDay = current.dose.localMinuteOfDay,
                insulinId = schedule.insulinId,
                standardDose = current.dose.standardDose,
            )
        }
    }

    private fun InsulinRecord.qualifiesForWindow(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Boolean = category == InsulinCategory.BASAL &&
        !isAirShot &&
        source in QUALIFYING_SOURCES &&
        eventTime.utcEpochMs >= fromUtcEpochMs &&
        eventTime.utcEpochMs < toUtcEpochMs

    private fun scheduleWindows(schedule: BasalSchedule, nowUtcEpochMs: Long): List<Window> {
        val nowOffsetSeconds = offsetResolver.offsetSecondsAt(nowUtcEpochMs)
        val localDayNow = toLocalEpochSecond(nowUtcEpochMs, nowOffsetSeconds)
            .floorDiv(SECONDS_PER_DAY)
        val windows = mutableListOf<Window>()
        for (dayOffset in -SEARCH_DAYS..SEARCH_DAYS) {
            val localDay = localDayNow + dayOffset
            for (dose in schedule.doses) {
                val localSecond = localDay * SECONDS_PER_DAY +
                    dose.localMinuteOfDay * SECONDS_PER_MINUTE
                val scheduledAt = resolveLocalTime(localSecond)
                windows += Window(
                    dose = dose,
                    scheduledAt = scheduledAt,
                    openUtcEpochMs = scheduledAt.utcEpochMs - HOUR_MS,
                )
            }
        }
        return windows.sortedBy { it.openUtcEpochMs }
    }

    private fun toLocalEpochSecond(utcEpochMs: Long, offsetSeconds: Int): Long =
        utcEpochMs.floorDiv(MILLIS_PER_SECOND) + offsetSeconds

    private fun resolveLocalTime(targetLocalSecond: Long): EventTime {
        val offsets = mutableSetOf<Int>()
        var probeSecond = targetLocalSecond - MAX_OFFSET_SECONDS
        val lastProbeSecond = targetLocalSecond + MAX_OFFSET_SECONDS
        while (probeSecond <= lastProbeSecond) {
            offsets += offsetResolver.offsetSecondsAt(probeSecond * MILLIS_PER_SECOND)
            probeSecond += OFFSET_PROBE_STEP_SECONDS
        }

        val candidates = offsets.map { offset ->
            val utcEpochMs = (targetLocalSecond - offset) * MILLIS_PER_SECOND
            val actualOffset = offsetResolver.offsetSecondsAt(utcEpochMs)
            Candidate(
                utcEpochMs = utcEpochMs,
                offsetSeconds = actualOffset,
                localEpochSecond = toLocalEpochSecond(utcEpochMs, actualOffset),
            )
        }
        val exact = candidates.filter { it.localEpochSecond == targetLocalSecond }
        val resolved = if (exact.isNotEmpty()) {
            exact.minBy { it.utcEpochMs }
        } else {
            // Spring-forward gap: the local time does not exist, so move forward by the gap.
            candidates
                .filter { it.localEpochSecond > targetLocalSecond }
                .minWithOrNull(
                    compareBy<Candidate> { it.localEpochSecond }.thenBy { it.utcEpochMs },
                )
                ?: error("Could not resolve local time")
        }
        return EventTime(resolved.utcEpochMs, resolved.offsetSeconds)
    }

    private data class Window(
        val dose: ScheduledBasalDose,
        val scheduledAt: EventTime,
        val openUtcEpochMs: Long,
    )

    private data class Candidate(
        val utcEpochMs: Long,
        val offsetSeconds: Int,
        val localEpochSecond: Long,
    )

    private companion object {
        const val SECONDS_PER_MINUTE = 60L
        const val SECONDS_PER_DAY = 86_400L
        const val MILLIS_PER_SECOND = 1_000L
        const val HOUR_MS = 3_600_000L
        const val DOSE_LOOKBACK_MS = 2 * 24 * HOUR_MS
        const val MAX_OFFSET_SECONDS = 18 * 3_600
        const val OFFSET_PROBE_STEP_SECONDS = 3_600L
        const val SEARCH_DAYS = 2L
        val QUALIFYING_SOURCES = setOf(SourceId.MANUAL, SourceId.NFC_PEN)
    }
}
