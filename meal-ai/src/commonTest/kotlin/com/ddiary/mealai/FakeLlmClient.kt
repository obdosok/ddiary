package com.ddiary.mealai

import com.ddiary.llm.LlmClient
import com.ddiary.llm.LlmRequest
import com.ddiary.llm.LlmResponse
import com.ddiary.llm.LlmStreamEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class FakeLlmClient(
    private val streamResponder: ((LlmRequest) -> List<LlmStreamEvent>)? = null,
    private val responder: (LlmRequest) -> LlmResponse,
) : LlmClient {
    private val _requests = mutableListOf<LlmRequest>()
    val requests: List<LlmRequest>
        get() = _requests.toList()

    override suspend fun complete(request: LlmRequest): LlmResponse {
        _requests.add(request)
        return responder(request)
    }

    override fun stream(request: LlmRequest): Flow<LlmStreamEvent> = flow {
        val custom = streamResponder
        if (custom != null) {
            _requests.add(request)
            for (event in custom(request)) {
                emit(event)
            }
        } else {
            val response = complete(request)
            if (response.rawOutput.isNotEmpty()) {
                emit(LlmStreamEvent.Delta(response.rawOutput))
            }
            emit(LlmStreamEvent.Done(response))
        }
    }
}
