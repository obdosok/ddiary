package com.ddiary.model

/** The tag every parameter set carries (spec 6.8); a changed method or constant is a new version. */
data class ModelVersion(val modelId: String, val version: Int) {
    init {
        require(modelId.isNotBlank()) { "modelId must not be blank" }
        require(version >= 1) { "version must be at least 1" }
    }
}
