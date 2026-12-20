package com.ddiary.app.full

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ddiary.ui.full.model.ModelParametersViewModel
import com.ddiary.ui.full.model.modelParametersRoute
import com.ddiary.ui.full.model.modelParametersSettingSection
import kotlinx.coroutines.flow.MutableStateFlow

/** The model parameters screen as a shell overlay opened from Settings (UI spec 0019 section 5). */
@Stable
internal class ModelParametersShell(
    val viewModel: ModelParametersViewModel,
    private val openFlow: MutableStateFlow<Boolean>,
) {
    fun open() {
        openFlow.value = true
    }

    fun close() {
        openFlow.value = false
    }

    @Composable
    fun isOpen(): Boolean = openFlow.collectAsStateWithLifecycle().value
}

@Composable
private fun rememberModelParametersShell(): ModelParametersShell {
    val context = LocalContext.current
    val wiring = (context.applicationContext as DdiaryApplication).modelParameters
    val locale = context.resources.configuration.locales[0]
    val viewModel: ModelParametersViewModel = viewModel(
        key = "model-parameters-${locale.toLanguageTag()}",
        factory = wiring.viewModelFactory(context, locale),
    )
    return remember(viewModel, wiring) { ModelParametersShell(viewModel, wiring.open) }
}

/** The Settings row "Model parameters" with its summary; opens the screen. */
@Composable
internal fun modelParametersSettingRow() {
    val shell = rememberModelParametersShell()
    val model = shell.viewModel.state.collectAsStateWithLifecycle().value.model
    modelParametersSettingSection(model, shell::open)
}

/** Shows the screen over the shell while it is open; returns true then. Back closes it. */
@Composable
internal fun modelParametersOverlay(snackbarHostState: SnackbarHostState, settings: SettingsViewModels): Boolean {
    val shell = rememberModelParametersShell()
    if (!shell.isOpen()) return false
    val unit = settings.settings.state.collectAsStateWithLifecycle().value.displayUnit
    BackHandler { shell.close() }
    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        modelParametersRoute(
            viewModel = shell.viewModel,
            unit = unit,
            snackbarHostState = snackbarHostState,
            modifier = Modifier.padding(padding),
        )
    }
    return true
}
