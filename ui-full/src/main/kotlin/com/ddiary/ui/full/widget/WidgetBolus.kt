package com.ddiary.ui.full.widget

/** A rapid-acting dose that is not an air shot; basal and air shots never reach this type (UI spec 0015 section 2). */
data class WidgetBolus(val timeMs: Long, val units: Double)
