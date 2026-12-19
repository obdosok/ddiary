package com.ddiary.platform.logging

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger

data class LoggingComponents(
    val logger: Logger,
    val clock: Clock,
    val idGenerator: IdGenerator,
    val logReader: LogReader = LogReader.EMPTY,
)
