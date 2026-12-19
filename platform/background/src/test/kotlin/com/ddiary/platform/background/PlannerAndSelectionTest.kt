package com.ddiary.platform.background

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlannerAndSelectionTest {
    @Test
    fun nextTimeComesFromTheShortestInterval() {
        val plan = TickPlanner.plan(10_000L, listOf(300_000L, 90_000L), canScheduleExact = true)
        assertEquals(TickPlan(100_000L, exact = true), plan)
    }

    @Test
    fun intervalBelowOneMinuteIsRaisedToOneMinute() {
        assertEquals(70_000L, TickPlanner.plan(10_000L, listOf(5_000L), false)?.triggerAtMs)
    }

    @Test
    fun noJobsMeansNoTick() {
        assertNull(TickPlanner.plan(0L, emptyList(), true))
    }

    @Test
    fun inexactWhenExactAlarmsAreNotAllowed() {
        assertEquals(false, TickPlanner.plan(0L, listOf(60_000L), false)?.exact)
    }

    @Test
    fun typeWithoutPermissionIsLeftOutAndItsJobIsInactive() {
        val ble = FakeJob(foregroundTypes = setOf(ForegroundType.CONNECTED_DEVICE))
        val plain = FakeJob()
        val setup = testSetup(listOf(plain, ble), isTypeAllowed = { false })

        assertEquals(setOf(ForegroundType.SPECIAL_USE), JobSelection.allowedTypes(setup.jobs, setup.isTypeAllowed))
        assertEquals(listOf<BackgroundJob>(plain), JobSelection.activeJobs(setup))
    }

    @Test
    fun grantedTypeIsInTheMaskAndItsJobIsActive() {
        val ble = FakeJob(foregroundTypes = setOf(ForegroundType.CONNECTED_DEVICE))
        val setup = testSetup(listOf(ble))
        val allowed = JobSelection.allowedTypes(setup.jobs, setup.isTypeAllowed)

        assertEquals(
            ForegroundType.SPECIAL_USE.serviceTypeFlag or ForegroundType.CONNECTED_DEVICE.serviceTypeFlag,
            JobSelection.serviceTypeMask(allowed),
        )
        assertEquals(listOf<BackgroundJob>(ble), JobSelection.activeJobs(setup))
    }
}
