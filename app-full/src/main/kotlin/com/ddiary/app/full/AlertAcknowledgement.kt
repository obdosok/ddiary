package com.ddiary.app.full

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ddiary.insights.AlertKind

/** One acknowledgement of a posted glucose alert, carried by the notification's actions (spec 0007 §6). */
internal data class AlertAcknowledgement(val kind: AlertKind, val postId: Long) {
    fun toIntent(context: Context): Intent = Intent(context, AlertAcknowledgeReceiver::class.java)
        .putExtra(EXTRA_KIND, kind.name)
        .putExtra(EXTRA_POST_ID, postId)

    companion object {
        private const val EXTRA_KIND = "alert_kind"
        private const val EXTRA_POST_ID = "alert_post_id"

        /** Null for an intent that is not a well-formed acknowledgement. */
        fun from(intent: Intent): AlertAcknowledgement? {
            val kind = AlertKind.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_KIND) }
            val postId = intent.getLongExtra(EXTRA_POST_ID, -1L)
            return if (kind == null || postId < 0L) null else AlertAcknowledgement(kind, postId)
        }
    }
}

internal fun interface AlertAcknowledger {
    fun acknowledge(kind: AlertKind, postId: Long)
}

/** Passes the acknowledgement on and removes the notification the user answered; false for a malformed intent. */
internal fun handleAlertAcknowledgement(
    intent: Intent,
    acknowledger: AlertAcknowledger,
    manager: NotificationManager,
): Boolean {
    val acknowledgement = AlertAcknowledgement.from(intent) ?: return false
    acknowledger.acknowledge(acknowledgement.kind, acknowledgement.postId)
    manager.cancel(alertNotificationId(acknowledgement.kind))
    return true
}

/** Not exported: only the explicit, immutable pending intents of the alert notifications reach it. */
internal class AlertAcknowledgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val application = context.applicationContext as DdiaryApplication
        handleAlertAcknowledgement(
            intent,
            AlertAcknowledger { kind, postId ->
                application.hypoAlertState.onAcknowledged(kind, postId)
                application.glucoseAlerts.acknowledge(kind, postId)
            },
            context.getSystemService(NotificationManager::class.java),
        )
    }
}
