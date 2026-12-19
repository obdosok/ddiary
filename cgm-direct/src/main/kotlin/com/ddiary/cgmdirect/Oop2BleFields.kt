package com.ddiary.cgmdirect

/**
 * Names of the glucose value and the sensor minute in the BLE decode reply. Spec 0008 item 11 names
 * the reply action but no such fields (open interface fact), so the composition root supplies them.
 */
class Oop2BleFields(val glucose: String, val sensorMinute: String)
