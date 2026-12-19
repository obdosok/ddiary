package com.ddiary.ui.full.cgm

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalTime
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
class DirectCgmSensorScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val pinned = DirectCgmModel(oop2 = Oop2Status.Pinned)

    @Test
    fun emptyStateShowsNotSetUpTheOop2LineAndTheScanHint() {
        show(DirectCgmUiState(model = pinned))
        composeRule.onNodeWithText("Not set up").assertIsDisplayed()
        composeRule.onNodeWithText("OOP2 installed · signature pinned").assertIsDisplayed()
        composeRule.onNodeWithText("Start the sensor in LibreLink first, then hold the phone to it.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Scan again").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Release sensor").assertDoesNotExist()
        composeRule.onNodeWithText("New sensor").assertDoesNotExist()
    }

    @Test
    fun streamingCardShowsEveryLineAndNoGlucoseValue() {
        val sensor = card(SensorPill.Streaming(1)).copy(lastScan = LastNfcScan(LocalTime.of(13, 20), 37))
        show(DirectCgmUiState(model = pinned.copy(sensor = sensor)))
        composeRule.onNodeWithText("Libre 2 · SERIAL1").assertIsDisplayed()
        composeRule.onNodeWithText("Streaming · 1 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Running 3 d 4 h · ends in 10 d 20 h").assertIsDisplayed()
        composeRule.onNodeWithText("Last NFC scan 13:20 · +37 history points").assertIsDisplayed()
        composeRule.onNodeWithText("Scale: factory").assertIsDisplayed()
        composeRule.onNodeWithText("Release sensor").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("New sensor").assertDoesNotExist()
    }

    @Test
    fun warmUpPillShowsTheTimeLeft() {
        show(DirectCgmUiState(model = pinned.copy(sensor = card(SensorPill.WarmUp(42)))))
        composeRule.onNodeWithText("Warm-up · 42 min left").assertIsDisplayed()
    }

    @Test
    fun noPacketsPillShowsTheFillHint() {
        show(DirectCgmUiState(model = pinned.copy(sensor = card(SensorPill.NoPackets(12)))))
        composeRule.onNodeWithText("No packets for 12 min · reconnecting").assertIsDisplayed()
        composeRule.onNodeWithText("Hold the phone to the sensor to fill the history").assertIsDisplayed()
    }

    @Test
    fun endedPillOffersNewSensorThatStartsAScan() {
        var newSensor = 0
        show(
            DirectCgmUiState(model = pinned.copy(sensor = card(SensorPill.Ended))),
            DirectCgmActions(onNewSensor = { newSensor += 1 }),
        )
        composeRule.onNodeWithText("Sensor ended").assertIsDisplayed()
        composeRule.onNodeWithText("New sensor").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, newSensor)
    }

    @Test
    fun scanProgressLinesShowTheHoldHintAndTheReadingLine() {
        show(DirectCgmUiState(model = pinned, scan = ScanProgress.HoldPhone))
        composeRule.onNodeWithText("Hold the phone to the sensor").assertIsDisplayed()
        show(DirectCgmUiState(model = pinned, scan = ScanProgress.Reading))
        composeRule.onNodeWithText("Reading the sensor…").assertIsDisplayed()
    }

    @Test
    fun everyErrorHasItsTextAndTheLastGoodCardStays() {
        val texts = mapOf(
            DirectCgmError.Oop2Timeout to "OOP2 did not answer — try again",
            DirectCgmError.Unsupported to "This sensor is not supported",
            DirectCgmError.NotStarted to "Sensor not started — start it in LibreLink",
            DirectCgmError.ScanFailed to "Scan failed — hold the phone still and try again",
        )
        texts.forEach { (error, text) ->
            show(DirectCgmUiState(model = pinned.copy(sensor = card()), error = error))
            composeRule.onNodeWithText(text).assertIsDisplayed()
            composeRule.onNodeWithText("Libre 2 · SERIAL1").assertIsDisplayed()
        }
    }

    @Test
    fun missingOop2ShowsItsErrorWithAHelpLink() {
        var help = 0
        show(
            DirectCgmUiState(
                model = DirectCgmModel(oop2 = Oop2Status.NotInstalled),
                error = DirectCgmError.Oop2NotInstalled,
            ),
            DirectCgmActions(onOpenOop2Help = { help += 1 }),
        )
        composeRule.onAllNodesWithText("OOP2 not installed").assertCountEquals(2)
        composeRule.onNodeWithText("What is OOP2?").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, help)
    }

    @Test
    fun bluetoothPermissionLineOffersAllow() {
        var allowed = 0
        show(
            DirectCgmUiState(model = pinned.copy(bluetoothPermissionNeeded = true)),
            DirectCgmActions(onAllowBluetooth = { allowed += 1 }),
        )
        composeRule.onNodeWithText("Bluetooth permission needed").assertIsDisplayed()
        composeRule.onNodeWithText("Allow").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, allowed)
    }

    @Test
    fun changedSignatureLineOffersReview() {
        var review = 0
        show(
            DirectCgmUiState(model = DirectCgmModel(oop2 = Oop2Status.SignatureChanged)),
            DirectCgmActions(onReviewOop2 = { review += 1 }),
        )
        composeRule.onNodeWithText("OOP2 signature changed").assertIsDisplayed()
        composeRule.onNodeWithText("Review").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, review)
    }

    @Test
    fun takeoverDialogShowsItsTextAndBothActions() {
        var confirmed = 0
        var dismissed = 0
        show(
            DirectCgmUiState(model = pinned, dialog = DirectCgmDialog.TakeOver("SERIAL1")),
            DirectCgmActions(onTakeOverConfirm = { confirmed += 1 }, onDismissDialog = { dismissed += 1 }),
        )
        composeRule.onNodeWithText("Take over the sensor?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "ddiary will be the only app getting this sensor's Bluetooth. The companion and LibreLink stop " +
                "getting live values and alarms. Values use the factory scale, without meter calibration. " +
                "To give the sensor back, scan it in the companion.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Take over and scan").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test
    fun releaseDialogShowsItsTextAndBothActions() {
        var released = 0
        show(
            DirectCgmUiState(model = pinned.copy(sensor = card()), dialog = DirectCgmDialog.Release),
            DirectCgmActions(onReleaseConfirm = { released += 1 }),
        )
        composeRule.onNodeWithText(
            "ddiary stops reading this sensor. Scan it in the companion or LibreLink to give it back.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
        composeRule.onNodeWithText("Release").performClick()
        assertEquals(1, released)
    }

    @Test
    fun signatureDialogShowsItsTextAndBothActions() {
        var trusted = 0
        show(
            DirectCgmUiState(
                model = DirectCgmModel(oop2 = Oop2Status.SignatureChanged),
                dialog = DirectCgmDialog.Oop2SignatureChanged,
            ),
            DirectCgmActions(onTrustOop2 = { trusted += 1 }),
        )
        composeRule.onNodeWithText(
            "The OOP2 app was reinstalled with a different signature. Use it only if you installed it yourself.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Not now").assertIsDisplayed()
        composeRule.onNodeWithText("Trust new signature").performClick()
        assertEquals(1, trusted)
    }

    @Test
    fun dataSourcesRowShowsEveryStatusLine() {
        val lines = listOf(
            null to "Not set up",
            SensorPill.Streaming(2) to "Streaming · 2 min ago",
            SensorPill.WarmUp(42) to "Warm-up · 42 min left",
            SensorPill.NoPackets(12) to "No packets for 12 min · reconnecting",
            SensorPill.Ended to "Sensor ended",
        )
        var rowClicks = 0
        val rowModel = mutableStateOf(pinned)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { directCgmSourceRow(rowModel.value, onClick = { rowClicks += 1 }) }
        }
        lines.forEach { (pill, text) ->
            rowModel.value = pinned.copy(sensor = pill?.let { card(it) })
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Libre 2 direct").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }
        composeRule.onNodeWithText("Libre 2 direct").performClick()
        assertEquals(1, rowClicks)
    }

    private val shown = mutableStateOf(DirectCgmUiState() to DirectCgmActions())
    private var started = false

    private fun show(state: DirectCgmUiState, actions: DirectCgmActions = DirectCgmActions()) {
        shown.value = state to actions
        if (!started) {
            started = true
            composeRule.setContent {
                DdiaryTheme(darkTheme = false) {
                    val (current, currentActions) = shown.value
                    directCgmSensorScreen(state = current, actions = currentActions)
                }
            }
        }
        composeRule.waitForIdle()
    }
}
