package com.ddiary.mealai

import com.ddiary.llm.LlmToolDefinition

class RegisteredTool(
    val definition: LlmToolDefinition,
    val executor: (argumentsJson: String) -> ToolExecutionResult,
)
