// SmartGeoLandmarks/app/src/test/java/com/example/landmarks/util/UrlUtilsTest.kt
package com.example.landmarks.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlUtilsTest {

    @Test
    fun resolveImageUrl_relativePath_prefixesBaseUrl() {
        assertEquals(
            "https://labs.anontech.info/cse489/exm3/uploads/pic.jpg",
            UrlUtils.resolveImageUrl("uploads/pic.jpg")
        )
        assertEquals(
            "https://labs.anontech.info/cse489/exm3/uploads/pic.jpg",
            UrlUtils.resolveImageUrl("/uploads\\/pic.jpg")
        )
    }

    @Test
    fun resolveImageUrl_absoluteUrls_preservesHttpsAndUpgradesHttp() {
        assertEquals(
            "https://cdn.example.org/img.png",
            UrlUtils.resolveImageUrl("https://cdn.example.org/img.png")
        )
        assertEquals(
            "https://cdn.example.org/img.png",
            UrlUtils.resolveImageUrl("http://cdn.example.org/img.png")
        )
    }

    @Test
    fun resolveImageUrl_emptyOrNull_returnsNull() {
        assertNull(UrlUtils.resolveImageUrl(null))
        assertNull(UrlUtils.resolveImageUrl(""))
        assertNull(UrlUtils.resolveImageUrl("   "))
        assertNull(UrlUtils.resolveImageUrl("null"))
    }
}
