package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.update.UpdateRelease
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class UpdateReleaseTest {
    private fun metadata() = JSONObject()
        .put("versionCode", 5)
        .put("versionName", "1.4")
        .put("sha256", "a".repeat(64))
        .put("signerSha256", "b".repeat(64))
        .put("sizeBytes", 12_000_000)

    @Test fun newerVersionUsesNumericCodeNotStringOrder() {
        val release = UpdateRelease.parse(metadata().toString())
        assertTrue(release.isNewerThan(4))
        assertFalse(release.isNewerThan(5))
        assertFalse(release.isNewerThan(6))
        assertEquals("v1.4", release.tag)
        assertTrue(release.downloadUrl.endsWith("/v1.4/UT61D-Connect.apk"))
    }

    @Test fun rejectsUnsafeReleaseTag() {
        assertThrows(IllegalArgumentException::class.java) {
            UpdateRelease.parse(metadata().put("versionName", "../../other").toString())
        }
    }

    @Test fun rejectsMalformedHashAndOversizedApk() {
        assertThrows(IllegalArgumentException::class.java) {
            UpdateRelease.parse(metadata().put("sha256", "bad").toString())
        }
        assertThrows(IllegalArgumentException::class.java) {
            UpdateRelease.parse(metadata().put("sizeBytes", UpdateRelease.MAX_APK_BYTES + 1).toString())
        }
    }

    @Test fun parsesUppercaseCertificateHash() {
        val release = UpdateRelease.parse(metadata().put("signerSha256", "B".repeat(64)).toString())
        assertEquals("b".repeat(64), release.signerSha256)
    }
}
