package com.ddiary.ui.full.home

import android.content.res.Resources
import com.ddiary.insights.TrendArrow
import com.ddiary.ui.full.R

data class LevelBGlanceLabels(
    val inRange: String,
    val belowRange: String,
    val aboveRange: String,
    val appComputed: String,
    val trendTemplate: String,
    val deltaTemplate: String,
    val plusTemplate: String,
    val minusTemplate: String,
    val trendWord: (TrendArrow) -> String,
)

fun levelBGlanceLabels(resources: Resources) = LevelBGlanceLabels(
    inRange = resources.getString(R.string.widget_in_range),
    belowRange = resources.getString(R.string.widget_below_range),
    aboveRange = resources.getString(R.string.widget_above_range),
    appComputed = resources.getString(R.string.full_trend_app_spoken),
    trendTemplate = resources.getString(R.string.full_trend_content_description),
    deltaTemplate = resources.getString(R.string.full_trend_delta_description),
    plusTemplate = resources.getString(R.string.full_trend_plus),
    minusTemplate = resources.getString(R.string.full_trend_minus),
    trendWord = { resources.getString(trendWordRes(it)) },
)
