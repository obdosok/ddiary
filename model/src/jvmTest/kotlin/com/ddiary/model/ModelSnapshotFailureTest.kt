package com.ddiary.model

import com.ddiary.common.LogEventCode
import com.ddiary.common.Severity
import com.ddiary.dataf.ModelProfile
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class ModelSnapshotFailureTest {
    private val now = 1_800_000_000_000L
    private val insulin = FakeInsulinRange()
    private val meals = FakeMeals()
    private val profile = FakeProfile()
    private val logger = RecordingLogger()
    private val service = ModelSnapshotService(insulin, meals, profile, logger, CountingIdGenerator())

    private suspend fun failure(): ModelSnapshotException =
        assertFailsWith<ModelSnapshotException> { service.snapshotAt(now, 0) }

    private fun assertLoggedOnce(code: String) {
        val record = logger.records.single()
        assertEquals(LogEventCode(code), record.eventCode)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(now, record.utcEpochMs)
        assertEquals(IllegalStateException::class.qualifiedName, record.error?.typeName)
    }

    @Test
    fun anInsulinReadFailureIsLoggedOnceAndSurfacesTyped() = runTest {
        insulin.failure = IllegalStateException("secret 7.5 U")
        assertEquals(ModelSnapshotException.Reason.DIARY_READ_FAILED, failure().reason)
        assertLoggedOnce("model.diary_read_failed")
    }

    @Test
    fun aMealReadFailureIsLoggedOnceAndSurfacesTyped() = runTest {
        meals.failure = IllegalStateException("x")
        assertEquals(ModelSnapshotException.Reason.DIARY_READ_FAILED, failure().reason)
        assertLoggedOnce("model.diary_read_failed")
    }

    @Test
    fun aFailingAbsorptionMappingIsLoggedOnceAndSurfacesAsADiaryFailure() = runTest {
        meals.readings = listOf(mealReading(now - 1, 40.0))
        val failing = ModelSnapshotService(
            insulin, meals, profile, logger, CountingIdGenerator(),
            absorptionTauFor = { throw IllegalStateException("speed 3.5") },
        )
        assertEquals(
            ModelSnapshotException.Reason.DIARY_READ_FAILED,
            assertFailsWith<ModelSnapshotException> { failing.snapshotAt(now, 0) }.reason,
        )
        assertLoggedOnce("model.diary_read_failed")
    }

    @Test
    fun aCancelledAbsorptionMappingIsRethrownUntouched() = runTest {
        meals.readings = listOf(mealReading(now - 1, 40.0))
        val cancellation = CancellationException("cancelled")
        val cancelled = ModelSnapshotService(
            insulin, meals, profile, logger, CountingIdGenerator(),
            absorptionTauFor = { throw cancellation },
        )
        assertEquals(cancellation, assertFailsWith<CancellationException> { cancelled.snapshotAt(now, 0) })
        assertEquals(0, logger.records.size)
    }

    @Test
    fun aProfileReadFailureIsLoggedOnceAndSurfacesTyped() = runTest {
        profile.profileFailure = IllegalStateException("x")
        assertEquals(ModelSnapshotException.Reason.PROFILE_READ_FAILED, failure().reason)
        assertLoggedOnce("model.profile_read_failed")
    }

    @Test
    fun aTimingsReadFailureIsLoggedOnceAndSurfacesTyped() = runTest {
        profile.timingsFailure = IllegalStateException("x")
        assertEquals(ModelSnapshotException.Reason.PROFILE_READ_FAILED, failure().reason)
        assertLoggedOnce("model.profile_read_failed")
    }

    @Test
    fun anInvalidStoredProfileSurfacesAsAProfileFailure() = runTest {
        profile.profile = ModelProfile(
            bodyWeightKg = 5.0,
            manualIsfMgDlPerU = null,
            manualCarbFactorMgDlPerG = null,
            updatedAtMs = 1L,
        )
        assertEquals(ModelSnapshotException.Reason.PROFILE_READ_FAILED, failure().reason)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationIsRethrownUntouchedAndNotLogged() = runTest {
        val cancellation = CancellationException("cancelled")
        insulin.failure = cancellation
        assertEquals(cancellation, assertFailsWith<CancellationException> { service.snapshotAt(now, 0) })
        insulin.failure = null
        profile.profileFailure = cancellation
        assertEquals(cancellation, assertFailsWith<CancellationException> { service.snapshotAt(now, 0) })
        assertEquals(0, logger.records.size)
    }
}
