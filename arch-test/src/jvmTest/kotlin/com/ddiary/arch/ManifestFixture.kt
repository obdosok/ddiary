package com.ddiary.arch

internal fun validManifest(
    permission: String? = null,
    extraExported: String? = null,
    cleartext: Boolean = false,
    allowBackup: Boolean? = false,
): String = buildString {
    append("""<manifest xmlns:android="http://schemas.android.com/apk/res/android">""")
    if (permission != null) {
        append("""<uses-permission android:name="$permission" />""")
    }
    append("""<application""")
    if (allowBackup != null) {
        append(""" android:allowBackup="$allowBackup"""")
    }
    append(""" android:usesCleartextTraffic="$cleartext">""")
    append("""<activity android:name=".MainActivity" android:exported="true">""")
    append("""<intent-filter>""")
    append("""<action android:name="android.intent.action.MAIN" />""")
    append("""<category android:name="android.intent.category.LAUNCHER" />""")
    append("""</intent-filter>""")
    append("""</activity>""")
    if (extraExported != null) {
        append(extraExported)
    }
    append("""</application>""")
    append("""</manifest>""")
}

internal const val WIDGET_UPDATE = "android.appwidget.action.APPWIDGET_UPDATE"

internal val COMMON_PERMISSIONS = listOf(
    "android.permission.INTERNET",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
    "android.permission.RECEIVE_BOOT_COMPLETED",
    "android.permission.WAKE_LOCK",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.NFC",
)

internal fun widgetReceiver(
    name: String = ".WidgetReceiver",
    actions: List<String> = listOf(WIDGET_UPDATE),
    provider: Boolean = true,
): String = buildString {
    append("""<receiver android:name="$name" android:exported="true"><intent-filter>""")
    actions.forEach { append("""<action android:name="$it" />""") }
    append("""</intent-filter>""")
    if (provider) {
        append("""<meta-data android:name="android.appwidget.provider" android:resource="@xml/widget" />""")
    }
    append("""</receiver>""")
}

internal fun service(exported: String? = "false", type: String? = "specialUse"): String = buildString {
    append("""<service android:name=".SyncService"""")
    if (exported != null) append(""" android:exported="$exported"""")
    if (type != null) append(""" android:foregroundServiceType="$type"""")
    append(""" />""")
}
