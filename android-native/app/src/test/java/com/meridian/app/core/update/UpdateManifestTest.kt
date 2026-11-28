package com.meridian.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class UpdateManifestTest {

    private val validJson = """
        {
          "versionCode": 2,
          "versionName": "1.0.1",
          "url": "https://gbrilliant.xyz/meridian/meridian-1.0.1.apk",
          "sha256": "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
          "size": 12740704,
          "notes": "检查更新"
        }
    """.trimIndent()

    @Test
    fun parsesValidManifest() {
        val manifest = UpdateManifest.parse(validJson)

        assertEquals(2, manifest.versionCode)
        assertEquals("1.0.1", manifest.versionName)
        assertEquals(
            "https://gbrilliant.xyz/meridian/meridian-1.0.1.apk",
            manifest.apkUrl,
        )
        assertEquals(12_740_704L, manifest.size)
        assertEquals("检查更新", manifest.notes)
    }

    @Test
    fun onlyStrictlyNewerVersionCounts() {
        val manifest = UpdateManifest.parse(validJson)

        assertTrue(manifest.isNewerThan(1))
        assertFalse(manifest.isNewerThan(2))
        assertFalse(manifest.isNewerThan(3))
    }

    @Test
    fun rejectsHttpUrl() {
        assertInvalid(validJson.replace("https://", "http://"))
    }

    @Test
    fun rejectsForeignHost() {
        assertInvalid(
            validJson.replace(
                "https://gbrilliant.xyz/meridian/",
                "https://example.com/meridian/",
            ),
        )
    }

    @Test
    fun rejectsOtherPathPrefix() {
        assertInvalid(
            validJson.replace(
                "https://gbrilliant.xyz/meridian/",
                "https://gbrilliant.xyz/other/",
            ),
        )
    }

    @Test
    fun rejectsQueryString() {
        assertInvalid(validJson.replace(".apk", ".apk?download=1"))
    }

    @Test
    fun rejectsShortHash() {
        assertInvalid(validJson.replace(Regex("\"abcdef[0-9a-f]+\""), "\"abcdef\""))
    }

    @Test
    fun rejectsOversizedApk() {
        assertInvalid(validJson.replace("12740704", (UpdateManifest.MAX_APK_BYTES + 1).toString()))
    }

    @Test
    fun rejectsMissingVersion() {
        assertInvalid(validJson.replace("\"versionCode\": 2", "\"versionCode\": 0"))
    }

    @Test
    fun ignoresUnknownFields() {
        val manifest = UpdateManifest.parse(validJson.replace("\"notes\"", "\"channel\": \"beta\", \"notes\""))
        assertEquals("1.0.1", manifest.versionName)
    }

    @Test
    fun truncatesLongNotes() {
        val longNotes = "x".repeat(5000)
        val manifest = UpdateManifest.parse(validJson.replace("\"检查更新\"", "\"$longNotes\""))
        assertEquals(4000, manifest.notes.length)
    }

    private fun assertInvalid(json: String) {
        try {
            UpdateManifest.parse(json)
            fail("应当拒绝非法更新清单")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }
}
