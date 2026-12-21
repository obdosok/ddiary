package com.ddiary.app.full

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AlertCommand
import com.ddiary.insights.AlertKind
import com.ddiary.insights.AlertParams
import com.ddiary.platform.background.R as BackgroundR
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Turns the evaluator's commands into notifications; the only place that knows Android (T11.50). */
internal fun interface AlertNotifier {
    suspend fun apply(command: AlertCommand)
}

private const val NOTIFICATION_ID_BASE = 4111

// The monochrome ongoing icon: the launcher icon shows as a grey square in the status bar (spec 0015 §3).
private val alertSmallIcon = BackgroundR.drawable.ddiary_ongoing_notification

internal fun alertNotificationId(kind: AlertKind): Int = NOTIFICATION_ID_BASE + kind.ordinal

// A channel's sound and its Do Not Disturb bypass cannot change after creation, so the alarm-stream channels have
// new ids, the bypassing ones carry `_dnd`, and the old ones go (UI spec 0015 section 3, UI spec 0017).
internal fun alertChannelId(kind: AlertKind, vibrationOnly: Boolean = false, bypassDnd: Boolean = false): String =
    "${legacyAlertChannelId(kind, vibrationOnly)}_v2${if (bypassDnd) "_dnd" else ""}"

internal fun legacyAlertChannelId(kind: AlertKind, vibrationOnly: Boolean = false): String {
    val base = when (kind) {
        AlertKind.LOW -> "alert_low"
        AlertKind.HIGH -> "alert_high"
        AlertKind.NO_DATA -> "alert_no_data"
    }
    return if (vibrationOnly) "${base}_vibrate" else base
}

private fun AlertKind.bypassesDnd() = this != AlertKind.HIGH

private data class AlertText(val title: String, val text: String)

private fun timeText(utcEpochMs: Long): String =
    DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(utcEpochMs))

internal class AndroidAlertNotifier(
    private val context: Context,
    private val failures: AlertFailureLog,
    private val vibrationOnly: suspend () -> Boolean = { false },
    private val displayUnit: suspend () -> DisplayUnit,
) : AlertNotifier {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        AlertKind.entries.forEach {
            manager.deleteNotificationChannel(legacyAlertChannelId(it))
            manager.deleteNotificationChannel(legacyAlertChannelId(it, vibrationOnly = true))
            createChannel(it, vibrationOnly = false)
            createChannel(it, vibrationOnly = true)
        }
    }

    override suspend fun apply(command: AlertCommand) {
        when (command) {
            is AlertCommand.Clear -> manager.cancel(alertNotificationId(command.kind))
            is AlertCommand.Post -> if (postingAllowed()) {
                post(command, displayUnit(), vibrationOnly())
            } else {
                failures.warn(AlertFailureLog.POST_SKIPPED_NO_PERMISSION)
            }
        }
    }

    /** The user owns a channel once it exists, so DND bypass is only ever set here, on a `_dnd` channel. */
    private fun createChannel(kind: AlertKind, vibrationOnly: Boolean, bypassDnd: Boolean = false) {
        val name = when (kind) {
            AlertKind.LOW -> if (vibrationOnly) R.string.alert_channel_low_vibrate else R.string.alert_channel_low
            AlertKind.HIGH -> if (vibrationOnly) R.string.alert_channel_high_vibrate else R.string.alert_channel_high
            AlertKind.NO_DATA ->
                if (vibrationOnly) R.string.alert_channel_no_data_vibrate else R.string.alert_channel_no_data
        }
        val channel = NotificationChannel(
            alertChannelId(kind, vibrationOnly, bypassDnd),
            context.getString(name),
            NotificationManager.IMPORTANCE_HIGH,
        )
        // Alarm usage plays through the alarm stream, so the alert is heard when the ringer is silent.
        val alarmUsage = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        if (vibrationOnly) {
            channel.setSound(null, alarmUsage)
        } else {
            channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarmUsage)
        }
        channel.enableVibration(true)
        if (bypassDnd) channel.setBypassDnd(true)
        manager.createNotificationChannel(channel)
    }

    /** Creates the `_dnd` channel the first time a low or no-data alert posts with policy access. */
    private fun bypassNow(kind: AlertKind, vibrationOnly: Boolean): Boolean {
        if (!kind.bypassesDnd() || !manager.isNotificationPolicyAccessGranted) return false
        if (manager.getNotificationChannel(alertChannelId(kind, vibrationOnly, bypassDnd = true)) == null) {
            createChannel(kind, vibrationOnly, bypassDnd = true)
        }
        return true
    }

    private fun postingAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun post(command: AlertCommand.Post, unit: DisplayUnit, vibrationOnly: Boolean) {
        val kind = command.kind
        val channelId = alertChannelId(kind, vibrationOnly, bypassDnd = bypassNow(kind, vibrationOnly))
        val text = alertText(command, unit)
        val acknowledgement = AlertAcknowledgement(kind, command.postId)
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(alertSmallIcon)
            .setContentTitle(text.title)
            .setContentText(text.text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
            .setDeleteIntent(acknowledge(acknowledgement, kind.ordinal * 2 + 1))
            .addAction(0, context.getString(R.string.alert_action_ok), acknowledge(acknowledgement, kind.ordinal * 2))
        if (kind.bypassesDnd()) builder.setCategory(NotificationCompat.CATEGORY_ALARM)
        manager.notify(alertNotificationId(kind), builder.build())
    }

    private fun alertText(command: AlertCommand.Post, unit: DisplayUnit): AlertText {
        val params = command.params
        return when {
            params is AlertParams.Threshold && command.kind == AlertKind.LOW ->
                thresholdText(lowTitle(params), params, unit)
            params is AlertParams.Threshold && command.kind == AlertKind.HIGH ->
                thresholdText(context.getString(R.string.alert_high_title), params, unit)
            params is AlertParams.NoData && command.kind == AlertKind.NO_DATA -> AlertText(
                context.getString(R.string.alert_no_data_title, params.minutesWithoutData),
                context.getString(R.string.alert_no_data_text, timeText(params.lastReadingUtcEpochMs)),
            )
            else -> throw IllegalArgumentException("The alert kind does not match its parameters")
        }
    }

    private fun lowTitle(params: AlertParams.Threshold): String = params.persistentMinutes
        ?.let { context.getString(R.string.alert_low_persistent_title, it) }
        ?: context.getString(R.string.alert_low_title)

    private fun thresholdText(title: String, params: AlertParams.Threshold, unit: DisplayUnit): AlertText {
        val value = glucoseFormatter(context.resources, Locale.getDefault()).format(params.current, unit)
        return AlertText(
            title,
            context.getString(R.string.alert_value_text, value, timeText(params.readingUtcEpochMs)),
        )
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun acknowledge(acknowledgement: AlertAcknowledgement, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            acknowledgement.toIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
