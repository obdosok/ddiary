package com.ddiary.app.full

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.dataf.SqlDelightModelProfileRepository
import com.ddiary.dataf.db.LevelFDatabase
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.model.DailyBalanceIsfService
import com.ddiary.model.DailyBalanceSources
import com.ddiary.model.ModelSnapshotService
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.analytics.DailyBalancePort
import com.ddiary.ui.full.analytics.DailyBalanceViewModel
import com.ddiary.ui.full.model.ModelParametersViewModel
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** The model parameters screen's port and the factory of its state holder (`full` only, UI spec 0019). */
internal class ModelParametersWiring(
    private val port: LiveModelParametersPort,
    private val logging: LoggingComponents,
    val homeIob: HomeIobSource,
    private val dailyBalance: DailyBalancePort,
) {
    /** The state holder of the daily-balance ISF card in Analytics (UI spec 0008). */
    fun dailyBalanceViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            DailyBalanceViewModel(dailyBalance, logging.idGenerator, logging.clock, logging.logger)
        }
    }

    /** Whether the screen is shown over the shell; the Settings row and the shell overlay share it. */
    val open = MutableStateFlow(false)

    fun viewModelFactory(context: Context, locale: Locale): ViewModelProvider.Factory {
        val labels = UnitLabels(
            mgDl = context.getString(CoreR.string.manual_glucose_unit_mg_dl),
            mmolL = context.getString(CoreR.string.manual_glucose_unit_mmol_l),
        )
        return viewModelFactory {
            initializer {
                ModelParametersViewModel(
                    port = port,
                    formatter = GlucoseFormatter(locale, labels),
                    locale = locale,
                    idGenerator = logging.idGenerator,
                    clock = logging.clock,
                    logger = logging.logger,
                )
            }
        }
    }
}

/** The `:diary` range reads a model snapshot is built from (spec 0011 Behavior 11). */
internal class DiaryReads(
    val insulin: InsulinRangeReadRepository,
    val meals: MealRepository,
    val glucose: GlucoseRepository,
)

/** What the model wiring takes from the composition root; [database] is the Level F database opened once. */
internal class ModelParametersInputs(
    val logging: LoggingComponents,
    val database: LevelFDatabase,
    val reads: DiaryReads,
    val catalog: InsulinCatalogRepository,
    val offsets: LocalOffsetResolver,
)

internal fun modelParametersWiring(inputs: ModelParametersInputs): ModelParametersWiring {
    val logging = inputs.logging
    val profile = SqlDelightModelProfileRepository(inputs.database, logging.clock, Dispatchers.IO)
    val snapshots = ModelSnapshotService(
        insulin = inputs.reads.insulin,
        meals = inputs.reads.meals,
        glucoseBetween = inputs.reads.glucose::observeReadingsBetween,
        profile = profile,
        logger = logging.logger,
        idGenerator = logging.idGenerator,
    )
    val port = LiveModelParametersPort(profile, snapshots, inputs.catalog, logging.clock, inputs.offsets)
    val homeIob = HomeIobSource(
        snapshots = snapshots,
        changes = diaryChanges(inputs.reads.insulin, inputs.reads.meals, logging.clock),
        clock = logging.clock,
        offsets = inputs.offsets,
        logger = logging.logger,
        idGenerator = logging.idGenerator,
    )
    val balance = DailyBalanceIsfService(
        sources = DailyBalanceSources(inputs.reads.insulin, inputs.reads.meals, inputs.reads.glucose, profile),
        offsets = inputs.offsets,
        logger = logging.logger,
        idGenerator = logging.idGenerator,
    )
    val balancePort = LiveDailyBalancePort(balance, logging.clock, Dispatchers.Default)
    return ModelParametersWiring(port, logging, homeIob, balancePort)
}
