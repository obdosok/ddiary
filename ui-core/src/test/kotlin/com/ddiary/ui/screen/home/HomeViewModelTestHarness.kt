package com.ddiary.ui.screen.home

import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.composer.FakeInsulinRepository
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
    insulinRepository: FakeInsulinRepository = FakeInsulinRepository(),
    clock: FakeClock = FakeClock(1_800_000_000_000L),
    logger: FakeLogger = FakeLogger(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
): HomeViewModel = HomeViewModel(
    observeHome = ObserveHomeUseCase(repository, insulinRepository, clock),
    idGenerator = idGenerator,
    logger = logger,
    time = ManualGlucoseTime(clock, DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)),
    display = HomeDisplay(
        glucose = ManualGlucoseDisplay(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        ),
        insulinFormatter = InsulinDoseFormatter(Locale.ENGLISH),
        insulinUnitLabel = "U",
    ),
)
