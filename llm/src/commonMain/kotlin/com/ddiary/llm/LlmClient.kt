package com.ddiary.llm

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Transport-only LLM port; provider adapters live outside `:llm`
 * (see docs/adr/0007-layered-adapters-and-per-entity-entry-services.md).
 */
interface LlmClient {
    suspend fun complete(request: LlmRequest): LlmResponse

    fun stream(request: LlmRequest): Flow<LlmStreamEvent> = flow {
        val response = complete(request)
        if (response.rawOutput.isNotEmpty()) {
            emit(LlmStreamEvent.Delta(response.rawOutput))
        }
        emit(LlmStreamEvent.Done(response))
    }
}
