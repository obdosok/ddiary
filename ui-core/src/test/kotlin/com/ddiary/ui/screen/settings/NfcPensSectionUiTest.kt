package com.ddiary.ui.screen.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NfcPensSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = NfcPensActions(
        onPenClick = { calls += "pen=$it" },
        onOpenNfcSettings = { calls += "nfc-settings" },
    )
    private val row = NfcPenRow("SERIAL-1234", "NovoPen 6", "fiasp", "Fiasp", "1234", 1_700_000_000_000L)

    private fun show(state: NfcPensUiState) = composeRule.setContent {
        DdiaryTheme(darkTheme = false) { nfcPensSection(state, actions) }
    }

    @Test
    fun theRowShowsInsulinModelLastFourAndTheRelativeReadTime() {
        show(NfcPensUiState(pens = listOf(row), nowMs = 1_700_000_300_000L))

        composeRule.onNodeWithText("Fiasp").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("NovoPen 6 · No. …1234 · read 5 min").assertIsDisplayed().performClick()
        assertEquals(listOf("pen=SERIAL-1234"), calls)
    }

    @Test
    fun anEmptyListShowsTheHint() {
        show(NfcPensUiState())

        composeRule.onNodeWithText("No pens yet — hold a pen to the phone while ddiary is open").assertIsDisplayed()
    }

    @Test
    fun nfcOffShowsTheButtonAndMissingShowsNone() {
        show(NfcPensUiState(nfc = NfcState.OFF))

        composeRule.onNodeWithText("NFC is off — turn it on in the phone settings").assertIsDisplayed()
        composeRule.onNodeWithText("Open NFC settings").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("nfc-settings"), calls)
    }

    @Test
    fun nfcMissingShowsOnlyTheMessage() {
        show(NfcPensUiState(nfc = NfcState.MISSING))

        composeRule.onNodeWithText("This phone has no NFC").assertIsDisplayed()
        composeRule.onAllNodesWithText("Open NFC settings").assertCountEquals(0)
    }

    @Test
    fun theForgetConfirmationShowsItsMessageAndButtons() {
        show(NfcPensUiState(pens = listOf(row), dialog = NfcPenDialog.ForgetConfirm("SERIAL-1234")))

        composeRule.onNodeWithText(
            "Forget this pen? Doses already saved stay; the next read asks for the insulin again.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }
}
