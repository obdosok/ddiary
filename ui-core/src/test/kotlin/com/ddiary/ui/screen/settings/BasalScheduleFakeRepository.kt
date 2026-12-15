package com.ddiary.ui.screen.settings

import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.BasalScheduleRepository
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.SaveBasalScheduleUseCase
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class BasalScheduleFakeRepository(initial: BasalSchedule? = null) : BasalScheduleRepository {
    val schedule = MutableStateFlow(initial)
    val saved = mutableListOf<BasalSchedule?>()
    var failure: Throwable? = null

    override fun observeSchedule(): Flow<BasalSchedule?> = schedule

    override suspend fun save(schedule: BasalSchedule?) {
        failure?.let { throw it }
        saved += schedule
        this.schedule.value = schedule
    }

    fun emit(schedule: BasalSchedule?) {
        this.schedule.value = schedule
    }
}

internal fun createBasalScheduleViewModel(
    scheduleRepository: BasalScheduleFakeRepository = BasalScheduleFakeRepository(),
    catalogRepository: CatalogFakeRepository = CatalogFakeRepository(),
    insulinRepository: FakeInsulinRepository = FakeInsulinRepository(),
    logger: FakeLogger = FakeLogger(),
    idGenerator: FakeIdGenerator = FakeIdGenerator(),
): BasalScheduleViewModel = BasalScheduleViewModel(
    observeBasalSchedule = ObserveBasalScheduleUseCase(scheduleRepository),
    saveBasalSchedule = SaveBasalScheduleUseCase(
        repository = scheduleRepository,
        clock = FakeClock(1_700_000_000_000L),
        logger = logger,
    ),
    observeInsulinCatalog = ObserveInsulinCatalogUseCase(catalogRepository),
    resolveDefaultInsulin = ResolveDefaultInsulinUseCase(catalogRepository, insulinRepository),
    formatter = InsulinDoseFormatter(Locale.US),
    idGenerator = idGenerator,
)
