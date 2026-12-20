package com.ddiary.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class ModelVersionTest {
    @Test
    fun rejectsBlankModelId() {
        assertFailsWith<IllegalArgumentException> { ModelVersion(modelId = "", version = 1) }
        assertFailsWith<IllegalArgumentException> { ModelVersion(modelId = "   ", version = 1) }
    }

    @Test
    fun rejectsVersionBelowOne() {
        assertFailsWith<IllegalArgumentException> { ModelVersion(modelId = "isf", version = 0) }
        assertFailsWith<IllegalArgumentException> { ModelVersion(modelId = "isf", version = -1) }
    }

    @Test
    fun acceptsVersionOne() {
        assertEquals(1, ModelVersion(modelId = "isf", version = 1).version)
    }

    @Test
    fun equalTagsAreEqual() {
        assertEquals(ModelVersion("isf", 2), ModelVersion("isf", 2))
        assertNotEquals(ModelVersion("isf", 2), ModelVersion("isf", 3))
        assertNotEquals(ModelVersion("isf", 2), ModelVersion("k_carb", 2))
    }
}
