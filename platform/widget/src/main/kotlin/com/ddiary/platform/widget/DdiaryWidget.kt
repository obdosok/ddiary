package com.ddiary.platform.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import java.io.IOException

internal val COMPACT_SIZE = DpSize(110.dp, 40.dp)
internal val FULL_SIZE = DpSize(250.dp, 110.dp)

/** Home-screen glucose widget: value, source arrow, age and a 4-hour line (UI spec 0015). */
class DdiaryWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, FULL_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dependencies = (context.applicationContext as? WidgetDependenciesProvider)?.widgetDependencies
        val state = if (dependencies == null) WidgetState.Empty else loadOrEmpty(context, dependencies)
        provideContent { widgetContent(context, state) }
    }

    private suspend fun loadOrEmpty(context: Context, dependencies: WidgetDependencies): WidgetState = try {
        loadWidgetState(context, dependencies)
    } catch (error: IllegalStateException) {
        logWidgetFailure(dependencies, error)
        WidgetState.Empty
    } catch (error: IOException) {
        logWidgetFailure(dependencies, error)
        WidgetState.Empty
    }
}
