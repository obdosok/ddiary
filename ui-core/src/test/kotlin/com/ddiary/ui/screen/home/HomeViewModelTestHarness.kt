package com.ddiary.ui.screen.home

import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.ZoneOffset
import java.util.Locale

internal fun createHomeViewModel(
    repository: FakeGlucoseRepository = FakeGlucoseRepository(),
    clock: FakeClock = FakeClock(1_800_000_000_000L),
    logger: FakeLogger = FakeLogger(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
): HomeViewModel = HomeViewModel(
    observeReadings = ObserveGlucoseReadingsUseCase(repository),
    idGenerator = idGenerator,
    logger = logger,
    time = ManualGlucoseTime(clock, DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)),
    display = ManualGlucoseDisplay(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
    ),
)
