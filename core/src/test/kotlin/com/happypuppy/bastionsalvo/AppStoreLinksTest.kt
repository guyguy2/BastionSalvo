package com.happypuppy.bastionsalvo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStoreLinksTest {
    @Test
    fun validatesNumericAppleAppIdsOnly() {
        assertTrue(AppStoreLinks.isValidAppId("1234567890"))
        assertFalse(AppStoreLinks.isValidAppId(""))
        assertFalse(AppStoreLinks.isValidAppId("id12345"))
        assertFalse(AppStoreLinks.isValidAppId("com.happypuppy.bastionsalvo"))
    }

    @Test
    fun buildsWriteReviewUrlOrReturnsNullWhenBlank() {
        assertNull(AppStoreLinks.writeReviewUrl(""))
        assertNull(AppStoreLinks.writeReviewUrl("   "))
        assertEquals(
            "https://apps.apple.com/app/id6740000000?action=write-review",
            AppStoreLinks.writeReviewUrl(" 6740000000 "),
        )
    }
}
