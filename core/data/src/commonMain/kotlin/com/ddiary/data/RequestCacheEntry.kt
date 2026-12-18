package com.ddiary.data

/** One stored request as plain strings and numbers; `mode` is `meal` or `label` (CHECK in `llm_request`). */
data class RequestCacheEntry(
    val createdAtMs: Long,
    val requestHash: String,
    val mode: String,
    val inputText: String,
    val photoFileRef: String?,
    val responseJson: String,
    val providerHost: String,
    val model: String,
    val savedMealId: String?,
)
