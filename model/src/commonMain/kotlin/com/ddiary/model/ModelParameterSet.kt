package com.ddiary.model

/** The resolved ISF and K_carb; null when neither a manual value nor a default exists (spec 0011, Behavior 9). */
data class ModelParameterSet(val isf: ParameterValue<Double>?, val carbFactor: ParameterValue<Double>?)
