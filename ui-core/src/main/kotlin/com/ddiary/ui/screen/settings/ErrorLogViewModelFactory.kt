package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

fun errorLogViewModelFactory(dependencies: ErrorLogDependencies): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            ErrorLogViewModel(
                history = dependencies.history,
                idGenerator = dependencies.idGenerator,
                clock = dependencies.clock,
                logger = dependencies.logger,
                offsetResolver = dependencies.offsetResolver,
            )
        }
    }
