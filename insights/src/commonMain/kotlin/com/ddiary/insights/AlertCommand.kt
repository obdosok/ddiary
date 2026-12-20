package com.ddiary.insights

/** What the app should do with a glucose alert notification (docs/specs/0007-insights.md §5). */
sealed interface AlertCommand {
    val kind: AlertKind

    /** Post or re-post the alert for [kind]; [code] is the stable text key. */
    data class Post(
        override val kind: AlertKind,
        val params: AlertParams,
        val code: String = kind.code,
    ) : AlertCommand

    /** Remove the alert for [kind] because its episode ended. */
    data class Clear(override val kind: AlertKind) : AlertCommand
}
