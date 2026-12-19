package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/** Read entry point for the remembered NFC pens, newest read first (docs/specs/0004-diary.md section 2). */
class ObservePensUseCase(private val penRegistry: PenRegistry) {
    operator fun invoke(): Flow<List<RememberedPen>> = penRegistry.observePens()
}
