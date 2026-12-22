package com.ddiary.app.full

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind
import com.ddiary.insights.AlertParams
import kotlin.test.Test
import kotlin.test.assertEquals

class HypoAlertStateTest {
    private val state = HypoAlertState()

    private fun post(kind: AlertKind, postId: Long) = AlertCommand.Post(kind, params(kind), postId)

    private fun params(kind: AlertKind): AlertParams = when (kind) {
        AlertKind.NO_DATA -> AlertParams.NoData(lastReadingUtcEpochMs = 1L, minutesWithoutData = 30L)
        else -> AlertParams.Threshold(
            GlucoseValue.fromMgDl(54.0), GlucosePlausibilityStatus.OK, 1L, GlucoseValue.fromMgDl(70.0),
        )
    }

    @Test
    fun startsInactiveAndAPostedLowMakesItActive() {
        assertEquals(false, state.isActive)
        state.onCommand(post(AlertKind.LOW, 1))
        assertEquals(true, state.isActive)
    }

    @Test
    fun otherKindsNeverTouchIt() {
        state.onCommand(post(AlertKind.HIGH, 1))
        state.onCommand(post(AlertKind.NO_DATA, 2))
        assertEquals(false, state.isActive)
        state.onCommand(post(AlertKind.LOW, 3))
        state.onCommand(AlertCommand.Clear(AlertKind.HIGH))
        state.onAcknowledged(AlertKind.HIGH, 3)
        assertEquals(true, state.isActive)
    }

    @Test
    fun clearEndsIt() {
        state.onCommand(post(AlertKind.LOW, 1))
        state.onCommand(AlertCommand.Clear(AlertKind.LOW))
        assertEquals(false, state.isActive)
    }

    @Test
    fun acknowledgingTheCurrentPostEndsIt() {
        state.onCommand(post(AlertKind.LOW, 4))
        state.onAcknowledged(AlertKind.LOW, 4)
        assertEquals(false, state.isActive)
    }

    @Test
    fun anOlderAcknowledgementNeverClearsANewerPost() {
        state.onCommand(post(AlertKind.LOW, 4))
        state.onCommand(post(AlertKind.LOW, 5))
        state.onAcknowledged(AlertKind.LOW, 4)
        assertEquals(true, state.isActive)
        state.onAcknowledged(AlertKind.LOW, 5)
        assertEquals(false, state.isActive)
    }

    @Test
    fun anAcknowledgementLeftFromAnEarlierProcessNeverHidesLaterPosts() {
        state.onAcknowledged(AlertKind.LOW, 57)
        state.onCommand(post(AlertKind.LOW, 1))
        assertEquals(true, state.isActive)
    }
}
