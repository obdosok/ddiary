package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BasalScheduleTest {
    @Test
    fun keepsOneOrTwoDosesSortedByMinute() {
        val schedule = BasalSchedule(
            insulinId = "tresiba",
            doses = listOf(dose(20 * 60, 10.0), dose(8 * 60, 12.5)),
        )

        assertEquals("tresiba", schedule.insulinId)
        assertEquals(listOf(8 * 60, 20 * 60), schedule.doses.map { it.localMinuteOfDay })
        assertEquals(listOf(12.5, 10.0), schedule.doses.map { it.standardDose.units })
        assertEquals(
            schedule,
            BasalSchedule("tresiba", listOf(dose(8 * 60, 12.5), dose(20 * 60, 10.0))),
        )
    }

    @Test
    fun acceptsMidnightAndTheLastMinuteOfTheDay() {
        val midnight = BasalSchedule("lantus", listOf(dose(0, 10.0)))
        val lastMinute = BasalSchedule("lantus", listOf(dose(1_439, 10.0)))

        assertEquals(0, midnight.doses.single().localMinuteOfDay)
        assertEquals(1_439, lastMinute.doses.single().localMinuteOfDay)
    }

    @Test
    fun rejectsBlankInsulinId() {
        assertFailsWith<IllegalArgumentException> { BasalSchedule("", listOf(dose(15 * 60, 10.0))) }
        assertFailsWith<IllegalArgumentException> { BasalSchedule("   ", listOf(dose(15 * 60, 10.0))) }
    }

    @Test
    fun rejectsZeroStandardDose() {
        assertFailsWith<IllegalArgumentException> { ScheduledBasalDose(15 * 60, InsulinUnits(0.0)) }
    }

    @Test
    fun rejectsNoDoses() {
        assertFailsWith<IllegalArgumentException> { BasalSchedule("tresiba", emptyList()) }
    }

    @Test
    fun rejectsMoreThanTwoDoses() {
        assertFailsWith<IllegalArgumentException> {
            BasalSchedule(
                "tresiba",
                listOf(dose(8 * 60, 10.0), dose(14 * 60, 10.0), dose(20 * 60, 10.0)),
            )
        }
    }

    @Test
    fun rejectsMinuteOutsideTheDay() {
        assertFailsWith<IllegalArgumentException> { BasalSchedule("tresiba", listOf(dose(-1, 10.0))) }
        assertFailsWith<IllegalArgumentException> { BasalSchedule("tresiba", listOf(dose(1_440, 10.0))) }
    }

    @Test
    fun rejectsTwoDosesCloserThanTwoHours() {
        assertFailsWith<IllegalArgumentException> {
            BasalSchedule("tresiba", listOf(dose(8 * 60, 10.0), dose(9 * 60 + 59, 10.0)))
        }
    }

    @Test
    fun rejectsTwoDosesCloserThanTwoHoursAcrossMidnight() {
        assertFailsWith<IllegalArgumentException> {
            BasalSchedule("tresiba", listOf(dose(23 * 60, 10.0), dose(30, 10.0)))
        }
    }

    @Test
    fun acceptsTwoDosesExactlyTwoHoursApartAcrossMidnight() {
        val schedule = BasalSchedule(
            "tresiba",
            listOf(dose(23 * 60, 10.0), dose(60, 10.0)),
        )

        assertEquals(listOf(60, 23 * 60), schedule.doses.map { it.localMinuteOfDay })
    }

    @Test
    fun dosesFarEnoughApartRequiresAtLeastTwoHoursAroundTheClock() {
        assertTrue(BasalSchedule.dosesFarEnoughApart(8 * 60, 10 * 60))
        assertTrue(BasalSchedule.dosesFarEnoughApart(10 * 60, 8 * 60))
        assertFalse(BasalSchedule.dosesFarEnoughApart(8 * 60, 9 * 60 + 59))
        assertFalse(BasalSchedule.dosesFarEnoughApart(9 * 60 + 59, 8 * 60))
        assertTrue(BasalSchedule.dosesFarEnoughApart(23 * 60, 60))
        assertTrue(BasalSchedule.dosesFarEnoughApart(60, 23 * 60))
        assertFalse(BasalSchedule.dosesFarEnoughApart(23 * 60, 59))
        assertFalse(BasalSchedule.dosesFarEnoughApart(59, 23 * 60))
    }

    private fun dose(localMinuteOfDay: Int, units: Double): ScheduledBasalDose =
        ScheduledBasalDose(localMinuteOfDay, InsulinUnits(units))
}
