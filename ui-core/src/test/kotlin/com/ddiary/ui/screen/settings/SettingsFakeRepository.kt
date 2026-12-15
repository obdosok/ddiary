package com.ddiary.ui.screen.settings

import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SettingsFakeRepository(initial: DisplayUnit = DisplayUnit.MG_DL) : SettingsRepository {
    val saved = mutableListOf<DisplayUnit>()
    var failure: Throwable? = null
    private val unit = MutableStateFlow(initial)

    override fun observeDisplayUnit(): Flow<DisplayUnit> = unit.asStateFlow()

    override suspend fun setDisplayUnit(unit: DisplayUnit) {
        failure?.let { throw it }
        saved += unit
        this.unit.value = unit
    }
}
