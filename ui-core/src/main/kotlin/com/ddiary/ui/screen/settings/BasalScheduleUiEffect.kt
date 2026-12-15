package com.ddiary.ui.screen.settings

/** One-shot effects of the basal schedule screen; navigation lives in each app shell. */
sealed interface BasalScheduleUiEffect {
    data object NavigateBack : BasalScheduleUiEffect
}
