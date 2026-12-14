package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.performTextInput
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

internal fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
    LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

internal fun createComposerViewModel(
    clock: FakeClock = FakeClock(epochMs(2026, 12, 14, 12, 30)),
    repository: FakeGlucoseRepository = FakeGlucoseRepository(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
    logger: FakeLogger = FakeLogger(),
    converter: LocalDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
): ComposerViewModel = ComposerViewModel(
    entryService = GlucoseEntryService(repository, clock, idGenerator, logger),
    idGenerator = idGenerator,
    logger = logger,
    time = ManualGlucoseTime(clock, converter),
    display = ManualGlucoseDisplay(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
    ),
)

internal fun ComposeContentTestRule.showComposerSheet(
    viewModel: ComposerViewModel = createComposerViewModel().apply { onOpened() },
): ComposerViewModel {
    setContent {
        DdiaryTheme(darkTheme = false) {
            composerSheet(viewModel)
        }
    }
    waitForIdle()
    return viewModel
}

internal fun ComposeContentTestRule.enterGlucoseValue(value: String) {
    onNode(hasSetTextAction()).performTextInput(value)
    waitForIdle()
}
