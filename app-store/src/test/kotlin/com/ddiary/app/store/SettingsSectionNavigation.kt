package com.ddiary.app.store

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick

/** Opens the Settings tab, then the section [title] of the Settings start screen. */
internal fun ComposeTestRule.openSettingsSection(title: String) {
    listOf("Settings", title).forEach { row ->
        onNodeWithText(row).performClick()
        waitForIdle()
    }
}
