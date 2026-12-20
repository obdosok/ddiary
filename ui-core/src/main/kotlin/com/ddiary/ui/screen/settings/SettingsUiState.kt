package com.ddiary.ui.screen.settings

import com.ddiary.diary.BasalSchedule
import com.ddiary.domain.glucose.DisplayUnit

/** Immutable Settings state; only Kotlin/domain values so the state holder stays JVM-testable. */
data class SettingsUiState(
    val displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    val saveError: Boolean = false,
    val visibleInsulinNames: List<String> = emptyList(),
    val basalSchedule: BasalSchedule? = null,
    val catalog: InsulinCatalogUiState = InsulinCatalogUiState(),
    val sites: InjectionSitesUiState = InjectionSitesUiState(),
    val dataSources: DataSourcesUiState = DataSourcesUiState(),
    val healthConnect: HealthConnectSourceUiState = HealthConnectSourceUiState(),
    val ai: AiRowSummary = AiRowSummary(),
    val background: BackgroundUiState = BackgroundUiState(),
    val nfcPens: NfcPensUiState = NfcPensUiState(),
)
