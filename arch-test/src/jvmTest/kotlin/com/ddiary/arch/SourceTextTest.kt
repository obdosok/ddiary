package com.ddiary.arch

import kotlin.test.Test
import kotlin.test.assertEquals

class SourceTextTest {
    private val plain = "package com.ddiary.data\n\nimport android.content.Context\nimport kotlin.test.Test\n"

    @Test
    fun readsImportsWithAndWithoutABom() {
        assertEquals(listOf("android.content.Context", "kotlin.test.Test"), SourceText.imports(plain))
        assertEquals(listOf("android.content.Context", "kotlin.test.Test"), SourceText.imports("\uFEFF$plain"))
    }

    @Test
    fun readsThePackageWithAndWithoutABom() {
        assertEquals("com.ddiary.data", SourceText.packageName(plain))
        assertEquals("com.ddiary.data", SourceText.packageName("\uFEFF$plain"))
    }

    @Test
    fun normalizingRemovesOnlyTheLeadingBom() {
        assertEquals(plain, SourceText.normalized("\uFEFF$plain"))
        assertEquals(plain, SourceText.normalized(plain))
    }
}
