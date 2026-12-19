package com.ddiary.platform.widget

/** Implemented by the `Application`, so the receiver and the widget find their ports without a service locator. */
interface WidgetDependenciesProvider {
    val widgetDependencies: WidgetDependencies
}
