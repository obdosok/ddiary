package com.ddiary.platform.widget

import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** The only exported receiver of an app; it answers `APPWIDGET_UPDATE` (UI spec 0015). */
class DdiaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DdiaryWidget()
}
