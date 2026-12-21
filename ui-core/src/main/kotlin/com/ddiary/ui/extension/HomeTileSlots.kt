package com.ddiary.ui.extension

import androidx.compose.runtime.Composable

/**
 * Optional extras of the Home Insulin and Food tiles. The Insulin tile can take a tap (with [insulinOverlay]
 * composed beside it, e.g. a popup); the Food tile tap keeps opening the meal.
 */
class HomeTileSlots(
    val insulinLine: HomeTileLine? = null,
    val insulinOnClick: (() -> Unit)? = null,
    val insulinOverlay: (@Composable () -> Unit)? = null,
    val foodLine: HomeTileLine? = null,
)
