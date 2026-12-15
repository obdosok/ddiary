package com.ddiary.app.store

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import com.ddiary.ui.screen.settings.SettingsLanguage
import java.util.Locale

internal fun currentSettingsLanguage(context: Context): SettingsLanguage? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) appSettingsLanguage(context) else null

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun appSettingsLanguage(context: Context): SettingsLanguage {
    val chosen = context.getSystemService(LocaleManager::class.java).applicationLocales
    val locale: Locale = if (chosen.isEmpty) {
        context.resources.configuration.locales[0]
    } else {
        chosen[0]
    }
    return SettingsLanguage(locale.getDisplayName(locale))
}

internal fun openAppLanguageSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS)
        .setData(Uri.fromParts("package", context.packageName, null))
    context.startActivity(intent)
}

internal fun appVersionText(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
