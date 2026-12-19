package com.ddiary.ui.screen.settings

import java.io.File

/** One-shot effect of the Error log screen: the export file is ready for the system share sheet. */
sealed interface ErrorLogUiEffect {
    data class Share(val file: File) : ErrorLogUiEffect
}
