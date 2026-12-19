package com.ddiary.ui.screen.settings

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LocalOffsetResolver
import com.ddiary.common.Logger

/** Collaborators of the Error log state holder (UI spec 0005 section 10). */
data class ErrorLogDependencies(
    val history: LogHistory,
    val idGenerator: IdGenerator,
    val clock: Clock,
    val logger: Logger,
    val offsetResolver: LocalOffsetResolver,
)
