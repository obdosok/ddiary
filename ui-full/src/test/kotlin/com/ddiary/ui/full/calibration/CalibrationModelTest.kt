package com.ddiary.ui.full.calibration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CalibrationModelTest {
    @Test
    fun calibratedWhenTheCorrectionIsAtLeastOneMgDlInEitherDirection() {
        assertTrue(withCorrection(offset = -1.0).calibrated)
        assertTrue(withCorrection(offset = 1.0).calibrated)
        assertTrue(withCorrection(offset = -22.0).calibrated)
    }

    @Test
    fun notCalibratedBelowOneMgDlWithoutACorrectionOrWithTheSettingOff() {
        assertFalse(withCorrection(offset = -0.99).calibrated)
        assertFalse(withCorrection(offset = 0.0).calibrated)
        assertFalse(CalibrationModel().calibrated)
        assertFalse(withCorrection(offset = -22.0, enabled = false).calibrated)
    }

    @Test
    fun defaultModelIsOnWithNoCheck() {
        val model = CalibrationModel()
        assertEquals(true, model.enabled)
        assertEquals(emptyList(), model.fingersticks)
    }
}
