package com.ddiary.ui.screen.chart

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

/** Builds the chart state holder without referencing `com.ddiary.ui.R` from the app. */
fun chartViewModelFactory(dependencies: ChartDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            ChartViewModel(dependencies)
        }
    }
