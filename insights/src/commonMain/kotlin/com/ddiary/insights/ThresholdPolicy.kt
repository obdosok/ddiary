package com.ddiary.insights

// The persistent alarm ignores the pause and acknowledgements until the outside run ends.
internal fun ThresholdConfig.isPersistent(episode: ThresholdEpisode, nowMs: Long): Boolean =
    persistentMinutes != null && episode.outsideNow &&
        nowMs - episode.outsideRunStartMs >= persistentMinutes * MINUTE_MS

// A carbohydrate meal at or after the episode start pauses the bound for pauseMinutes from its event time.
internal fun ThresholdConfig.isPaused(episode: ThresholdEpisode, nowMs: Long): Boolean {
    val meal = rescueMealTimesMs.filter { it >= episode.startMs && it <= nowMs }.maxOrNull()
    return pauseMinutes != null && meal != null && nowMs - meal < pauseMinutes * MINUTE_MS
}
