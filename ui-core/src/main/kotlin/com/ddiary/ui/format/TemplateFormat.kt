package com.ddiary.ui.format

import java.util.Locale

internal fun formatTemplate(template: String, vararg args: String): String =
    String.format(Locale.ROOT, template, *args)
