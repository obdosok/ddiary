package com.ddiary.platform.background

import android.content.Context
import android.content.Intent

/**
 * The intent the launcher icon sends: no package, so it filterEquals the launcher's root intent and
 * Android brings the running task to the front instead of stacking a second activity (UI spec 0015 section 2).
 */
internal fun launcherTapIntent(context: Context): Intent? {
    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
    val activity = context.packageManager.queryIntentActivities(query, 0)
        .firstOrNull()?.activityInfo ?: return null
    return Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setClassName(activity.packageName, activity.name)
        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
}
