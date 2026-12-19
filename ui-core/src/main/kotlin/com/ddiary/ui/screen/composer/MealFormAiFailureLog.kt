package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.mealai.MealAiError

internal val MEAL_AI_FAILED = LogEventCode("ui.meal_ai_failed")

/** The fixed code suffix per failure kind; the reason text can carry model output, so it is never logged (T04.43). */
private fun MealAiError.logKind(): String = when (this) {
    is MealAiError.TransportFailure -> statusCode?.let { "http_$it" } ?: "no_response"
    is MealAiError.ContractViolation -> "contract_violation"
    is MealAiError.DosingAdviceRejected -> "dosing_advice_rejected"
    MealAiError.Refusal -> "refusal"
    MealAiError.Truncated -> "truncated"
    MealAiError.ToolLoopLimitExceeded -> "tool_loop_limit"
    MealAiError.CallBudgetExceeded -> "call_budget"
}

internal fun MealFormController.logAiResultFailure(error: MealAiError) {
    environment.logger.log(
        LogRecord(
            traceId = TraceId(environment.idGenerator.nextId()),
            utcEpochMs = environment.time.nowUtcEpochMs(),
            severity = Severity.WARN,
            eventCode = LogEventCode("${MEAL_AI_FAILED.value}.${error.logKind()}"),
            error = null,
        ),
    )
}
