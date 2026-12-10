package com.ddiary.mealai

class FakeLlmClient(
    private val responder: (LlmRequest) -> LlmResponse,
) : LlmClient {
    private val _requests = mutableListOf<LlmRequest>()
    val requests: List<LlmRequest>
        get() = _requests.toList()

    override suspend fun complete(request: LlmRequest): LlmResponse {
        _requests.add(request)
        return responder(request)
    }
}
