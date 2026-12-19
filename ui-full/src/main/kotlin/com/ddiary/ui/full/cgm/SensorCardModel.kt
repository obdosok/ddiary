package com.ddiary.ui.full.cgm

data class SensorCardModel(
    val serial: String,
    val pill: SensorPill,
    val runningMinutes: Int,
    val timeLeftMinutes: Int,
    val lastScan: LastNfcScan? = null,
)
