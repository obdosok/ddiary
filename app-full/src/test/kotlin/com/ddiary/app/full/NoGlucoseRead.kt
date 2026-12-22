package com.ddiary.app.full

import com.ddiary.diary.GlucoseReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The glucose range read of a snapshot service in tests that have no glucose. */
internal val noGlucoseRead: (Long, Long) -> Flow<List<GlucoseReading>> = { _, _ -> flowOf(emptyList()) }
