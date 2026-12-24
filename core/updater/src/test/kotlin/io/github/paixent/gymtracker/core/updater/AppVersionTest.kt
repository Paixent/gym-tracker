package io.github.paixent.gymtracker.core.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun `version code follows the formula in the app build file`() {
        assertEquals(1_000, AppVersion.fromTag("v0.1.0")?.code)
        assertEquals(1_002_003, AppVersion.fromTag("v1.2.3")?.code)
        assertEquals(12_034_567, AppVersion.fromTag("v12.34.567")?.code)
    }

    @Test
    fun `malformed tags are no version`() {
        listOf(
            "", "v", "1.2.3", "V1.2.3", "v1.2", "v1.2.3.4", "v1.2.x", "v1.2.3-beta", "v1.2.3 ", " v1.2.3", "v-1.2.3",
            "v01.2.3", "v1.02.3", "v1.2.3\n", "version1.2.3", "v1..3", "v٣.2.1",
        ).forEach { assertNull("Tag '$it'", AppVersion.fromTag(it)) }
    }

    @Test
    fun `tags with overflowing parts are no version`() {
        // Ab 1000 würde minor in major hineinrechnen, ab 2100 verweigert Android den versionCode.
        assertNull(AppVersion.fromTag("v1.1000.0"))
        assertNull(AppVersion.fromTag("v1.0.1000"))
        assertNull(AppVersion.fromTag("v2100.0.0"))
        assertNull(AppVersion.fromTag("v99999999999.0.0"))
        assertEquals(2_099_999_999, AppVersion.fromTag("v2099.999.999")?.code)
    }

    @Test
    fun `comparison is numeric and not textual`() {
        assertTrue(AppVersion.fromTag("v1.10.0")!! > AppVersion.fromTag("v1.9.9")!!)
        assertTrue(AppVersion.fromTag("v2.0.0")!! > AppVersion.fromTag("v1.999.999")!!)
    }

    @Test
    fun `version code converts back to the readable version`() {
        assertEquals("1.2.3", AppVersion.fromCode(1_002_003).toString())
        assertEquals("0.1.0", AppVersion.fromCode(1_000).toString())
    }
}
