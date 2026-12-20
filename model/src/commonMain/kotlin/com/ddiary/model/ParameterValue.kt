package com.ddiary.model

/** A parameter value with its origin and the version of the method that produced it (spec 0011, Behavior 2). */
data class ParameterValue<T>(val value: T, val origin: ParameterOrigin, val version: ModelVersion)
