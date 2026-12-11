package com.ddiary.llm

enum class LlmFinishReason {
    STOP,
    LENGTH,
    TOOL_CALLS,
    REFUSAL,
}
