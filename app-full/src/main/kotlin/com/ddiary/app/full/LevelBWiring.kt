package com.ddiary.app.full

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.common.IdGenerator
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.UpdateTargetRangeUseCase
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.ui.R as CoreR
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.settings.TargetRangeActions
import com.ddiary.ui.full.settings.TargetRangeViewModel
import com.ddiary.ui.full.settings.targetRangeSection
import java.util.Locale

/** Shares the Level B settings store and target-range use cases (UI spec 0014; spec 0007 section 1). */
data class LevelBWiring(
    val observeTargetRange: ObserveTargetRangeUseCase,
    val updateTargetRange: UpdateTargetRangeUseCase,
    val idGenerator: IdGenerator,
)

internal fun levelBWiring(context: Context, logging: LoggingComponents): LevelBWiring {
    val store = SharedPreferencesLevelBSettingsStore(context)
    return LevelBWiring(
        observeTargetRange = ObserveTargetRangeUseCase(store),
        updateTargetRange = UpdateTargetRangeUseCase(store, logging.clock, logging.logger),
        idGenerator = logging.idGenerator,
    )
}

/** Builds the target-range state holder with the resolved locale and its unit labels. */
internal fun LevelBWiring.targetRangeViewModelFactory(
    resources: Resources,
    locale: Locale,
): ViewModelProvider.Factory {
    val formatter = GlucoseFormatter(
        locale,
        UnitLabels(
            mgDl = resources.getString(CoreR.string.manual_glucose_unit_mg_dl),
            mmolL = resources.getString(CoreR.string.manual_glucose_unit_mmol_l),
        ),
    )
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

/** Composes the full Settings target-range section around the shared Level A extension slot. */
@Composable
internal fun targetRangeSettingsSection(viewModel: TargetRangeViewModel, displayUnit: DisplayUnit) {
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
    )
}
