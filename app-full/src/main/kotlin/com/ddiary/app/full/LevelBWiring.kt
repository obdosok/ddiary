package com.ddiary.app.full

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.GlucoseRepository
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.ObserveGlucoseTrendUseCase
import com.ddiary.insights.ObserveLatestRangeStatusUseCase
import com.ddiary.insights.ObservePeriodMetricsUseCase
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.ObserveTimeInRangeUseCase
import com.ddiary.insights.UpdateTargetRangeUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.analytics.AnalyticsViewModel
import com.ddiary.ui.full.analytics.InsightsAnalyticsSource
import com.ddiary.ui.full.home.LevelBHomeViewModel
import com.ddiary.ui.full.home.rememberLevelBChartSlots
import com.ddiary.ui.full.home.rememberRangeColors
import com.ddiary.ui.full.settings.TargetRangeActions
import com.ddiary.ui.full.settings.TargetRangeViewModel
import com.ddiary.ui.full.settings.targetRangeSection
import java.util.Locale
import kotlinx.coroutines.Dispatchers

/**
 * Shares the Level B settings store, target-range use cases, and Home observations
 * (UI spec 0014; spec 0007 sections 1-4).
 */
data class LevelBWiring(
    val observeTargetRange: ObserveTargetRangeUseCase,
    val updateTargetRange: UpdateTargetRangeUseCase,
    val observeLatestRangeStatus: ObserveLatestRangeStatusUseCase,
    val observeGlucoseTrend: ObserveGlucoseTrendUseCase,
    val observeTimeInRange: ObserveTimeInRangeUseCase,
    val observePeriodMetrics: ObservePeriodMetricsUseCase,
    val idGenerator: IdGenerator,
    val clock: Clock,
    val logger: Logger,
)

internal fun levelBWiring(
    context: Context,
    logging: LoggingComponents,
    glucoseRepository: GlucoseRepository,
): LevelBWiring {
    val store = SharedPreferencesLevelBSettingsStore(context)
    val observeTargetRange = ObserveTargetRangeUseCase(store)
    return LevelBWiring(
        observeTargetRange = observeTargetRange,
        updateTargetRange = UpdateTargetRangeUseCase(store, logging.clock, logging.logger),
        observeLatestRangeStatus = ObserveLatestRangeStatusUseCase(
            glucoseRepository,
            observeTargetRange,
            logging.clock,
        ),
        observeGlucoseTrend = ObserveGlucoseTrendUseCase(glucoseRepository, logging.clock),
        observeTimeInRange = ObserveTimeInRangeUseCase(
            glucoseRepository,
            observeTargetRange,
            logging.clock,
        ),
        observePeriodMetrics = ObservePeriodMetricsUseCase(
            glucoseRepository,
            store,
            observeTargetRange,
            logging.clock,
            Dispatchers.Default,
        ),
        idGenerator = logging.idGenerator,
        clock = logging.clock,
        logger = logging.logger,
    )
}

/** Builds the target-range state holder with the resolved locale and its unit labels. */
internal fun LevelBWiring.targetRangeViewModelFactory(
    resources: Resources,
    locale: Locale,
): ViewModelProvider.Factory {
    val formatter = glucoseFormatter(resources, locale)
    return viewModelFactory {
        initializer {
            TargetRangeViewModel(
                observeTargetRange = observeTargetRange,
                updateTargetRange = updateTargetRange,
                idGenerator = idGenerator,
                formatter = formatter,
            )
        }
    }
}

/** Builds the Analytics state holder over the period metrics (UI spec 0008). */
internal fun LevelBWiring.analyticsViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        AnalyticsViewModel(
            source = InsightsAnalyticsSource(observePeriodMetrics),
            idGenerator = idGenerator,
            clock = clock,
            logger = logger,
        )
    }
}

/** Builds the Level B Home state holder from the wired `:insights` observations. */
internal fun LevelBWiring.levelBHomeViewModelFactory(): ViewModelProvider.Factory = viewModelFactory {
    initializer {
        LevelBHomeViewModel(
            observeTargetRange = observeTargetRange::invoke,
            observeLatestRangeStatus = observeLatestRangeStatus::invoke,
            observeGlucoseTrend = observeGlucoseTrend::invoke,
            observeTimeInRange = observeTimeInRange::invoke,
        )
    }
}

/** Composes the Level B Home state and chart slots around the shared Level A slots. */
@Composable
internal fun rememberLevelBHomeSlots(
    wiring: LevelBWiring,
    resources: Resources,
    locale: Locale,
    displayUnit: DisplayUnit,
    homeIob: HomeIobSource,
): ChartSlots {
    val viewModel: LevelBHomeViewModel = viewModel(
        key = "level-b-home",
        factory = remember(wiring) { wiring.levelBHomeViewModelFactory() },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val iob by remember(homeIob) { homeIob.state }.collectAsStateWithLifecycle(initialValue = null)
    val formatter = remember(resources, locale) { glucoseFormatter(resources, locale) }
    val colors = rememberRangeColors()
    return rememberLevelBChartSlots(
        state = state,
        colors = colors,
        formatter = formatter,
        unit = displayUnit,
        iob = iob,
    )
}

/** Composes the full Settings target-range section around the shared Level A extension slot. */
@Composable
internal fun targetRangeSettingsSection(
    viewModel: TargetRangeViewModel,
    displayUnit: DisplayUnit,
    belowRange: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    targetRangeSection(
        state = state,
        actions = TargetRangeActions(
            onOpen = { viewModel.onOpen(displayUnit) },
            onLowChanged = viewModel::onLowChanged,
            onHighChanged = viewModel::onHighChanged,
            onReset = viewModel::onReset,
            onCancel = viewModel::onCancel,
            onSave = viewModel::onSaveClicked,
        ),
        displayUnit = displayUnit,
        belowRange = belowRange,
    )
}

internal fun glucoseFormatter(resources: Resources, locale: Locale): GlucoseFormatter = GlucoseFormatter(
    locale,
    UnitLabels(
        mgDl = resources.getString(CoreR.string.manual_glucose_unit_mg_dl),
        mmolL = resources.getString(CoreR.string.manual_glucose_unit_mmol_l),
    ),
)
