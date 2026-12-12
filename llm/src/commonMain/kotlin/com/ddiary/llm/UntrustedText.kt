package com.ddiary.llm

/**
 * Marks text from outside the app as data before it reaches a prompt (see docs/security/threat-model.md).
 */
object UntrustedText {
    const val TAG: String = "untrusted_input"

    private val tagOpener = Regex("""<(?=\s*/?\s*$TAG)""", RegexOption.IGNORE_CASE)

    fun wrap(text: String): String = "<$TAG>${tagOpener.replace(text, "&lt;")}</$TAG>"
}
