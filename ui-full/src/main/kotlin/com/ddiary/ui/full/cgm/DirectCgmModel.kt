package com.ddiary.ui.full.cgm

/** Live state the screen reads; `:app-full` maps it from `:cgm-direct` and `:data-f` (T11.23). */
data class DirectCgmModel(
    val oop2: Oop2Status = Oop2Status.NotInstalled,
    val sensor: SensorCardModel? = null,
    val bluetoothPermissionNeeded: Boolean = false,
)
