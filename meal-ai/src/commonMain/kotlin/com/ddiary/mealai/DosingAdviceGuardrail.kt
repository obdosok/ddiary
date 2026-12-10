package com.ddiary.mealai

/**
 * Deterministic dosing-advice guardrail over free-text LLM output fields
 * (see docs/adr/0001-architecture-and-ai-boundary.md).
 */
internal object DosingAdviceGuardrail {
    private val patterns: List<Regex> = listOf(
        Regex(
            """\b(insulin|bolus|basal|novorapid|humalog|fiasp|apidra|lantus|tresiba)\b""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""\b(inject|injection|dose|dosing|dosage)\b.*\b(unit|units|u)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b\d+([.,]\d+)?\s*(u|units?)\s+(of\s+)?(insulin|bolus|rapid)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(carb\s*ratio|icr|isf|correction\s*factor)\b""", RegexOption.IGNORE_CASE),
        Regex("""(инсулин\w*|болюс\w*|базал\w*|подкол\w*|укол\w*|дозировк\w*)""", RegexOption.IGNORE_CASE),
        Regex(
            """(ввести|введите|сделайте|колите|уколите).*\b\d+([.,]\d+)?\s*(ед\.?|единиц\w*)""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """\b\d+([.,]\d+)?\s*(ед\.?|единиц\w*)\s*(инсулин\w*|болюс\w*|коротк\w*|ультракоротк\w*)""",
            RegexOption.IGNORE_CASE,
        ),
    )

    fun containsDosingAdvice(texts: List<String>): Boolean =
        texts.any { text -> patterns.any { pattern -> pattern.containsMatchIn(text) } }
}
