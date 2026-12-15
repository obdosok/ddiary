package com.ddiary.ui.screen.composer

import com.ddiary.domain.insulin.InsulinCategory

/**
 * Content of the neutral possible-duplicate dialog, resolved from the existing record so the
 * wording never comes from the form (docs/specs/ui/0002-manual-insulin-logging.md section 4).
 */
data class InsulinDuplicatePrompt(
    val category: InsulinCategory,
    val doseText: String,
    val timeText: String,
    val fromNfcPen: Boolean,
)
