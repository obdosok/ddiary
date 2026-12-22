package com.ddiary.ui.full.model

/** A gastric emptying coefficient (kcal/h or minutes) with the default now and where the value comes from. */
data class CoefficientRow(val value: Double, val defaultValue: Double, val origin: ModelOrigin)
