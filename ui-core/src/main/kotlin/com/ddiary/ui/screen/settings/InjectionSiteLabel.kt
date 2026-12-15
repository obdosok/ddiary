package com.ddiary.ui.screen.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ddiary.diary.InjectionSiteOption
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.ui.R

/** Built-in site labels are localized; custom sites carry their stored name (UI spec 0005). */
@Composable
fun injectionSiteLabel(option: InjectionSiteOption): String =
    if (option.isBuiltIn) stringResource(option.site.builtInLabelRes()) else option.name.orEmpty()

@Composable
fun injectionSiteLabel(site: InjectionSite, options: List<InjectionSiteOption>): String {
    val option = options.firstOrNull { it.site == site }
    return if (option != null) injectionSiteLabel(option) else stringResource(site.builtInLabelRes())
}

internal fun InjectionSite.builtInLabelRes(): Int = when (this) {
    InjectionSite.ABDOMEN -> R.string.insulin_site_abdomen
    InjectionSite.THIGH -> R.string.insulin_site_thigh
    InjectionSite.ARM -> R.string.insulin_site_arm
    else -> R.string.insulin_site_label
}
