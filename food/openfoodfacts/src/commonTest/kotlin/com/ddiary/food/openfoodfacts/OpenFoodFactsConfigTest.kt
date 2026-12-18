package com.ddiary.food.openfoodfacts

import kotlin.test.Test
import kotlin.test.assertFailsWith

class OpenFoodFactsConfigTest {
    @Test
    fun acceptsHttpsAndLoopbackHttp() {
        for (url in listOf(
            "https://world.openfoodfacts.org", "https://off.example:8443/base/", "http://127.0.0.1",
            "http://127.0.0.1:8080", "http://[::1]", "http://[::1]:9000/x",
        )) {
            OpenFoodFactsConfig(baseUrl = url)
        }
    }

    @Test
    fun rejectsCleartextRemoteHostsAndMalformedUrls() {
        for (url in listOf(
            "http://world.openfoodfacts.org", "http://localhost", "http://127.0.0.1.evil.com", "https://", "https:///x",
            "https://user@host", "ftp://host", "world.openfoodfacts.org", "", "https://host name", "http://[::2]",
        )) {
            assertFailsWith<IllegalArgumentException>(url) { OpenFoodFactsConfig(baseUrl = url) }
        }
    }
}
