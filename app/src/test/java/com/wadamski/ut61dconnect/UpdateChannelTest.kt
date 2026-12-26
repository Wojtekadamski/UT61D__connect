package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.update.UpdateRelease
import com.wadamski.ut61dconnect.model.AppPreferences
import org.junit.Assert.*
import org.junit.Test

class UpdateChannelTest {
    private fun release(code: Long,name: String) = UpdateRelease(code,name,"a".repeat(64),"b".repeat(64),100)
    @Test fun betaIsOptInAndNewerStableWins() {
        val stable = release(23,"2.2.1")
        val beta = release(24,"2.3.0-beta.1")
        assertFalse(AppPreferences().betaUpdates)
        assertSame(stable,UpdateRelease.choose(stable,beta,false))
        assertSame(beta,UpdateRelease.choose(stable,beta,true))
        val next = release(25,"2.3.0")
        assertSame(next,UpdateRelease.choose(next,beta,true))
        assertFalse(stable.isNewerThan(beta.versionCode))
    }

    @Test fun betaTagAndMetadataAreStrictlyValidated() {
        assertTrue(UpdateRelease.isBetaTag("v2.3.0-beta.1"))
        assertFalse(UpdateRelease.isBetaTag("v2.3.0"))
        assertFalse(UpdateRelease.isBetaTag("v2.3.0-beta.1/../file"))
        val json = """{"versionCode":24,"versionName":"2.3.0-beta.1","sha256":"${"a".repeat(64)}","signerSha256":"${"b".repeat(64)}","sizeBytes":100}"""
        val parsed = UpdateRelease.parse(json)
        assertTrue(parsed.isBeta)
        assertEquals("v2.3.0-beta.1",parsed.tag)
        assertTrue(runCatching { UpdateRelease.parse(json.replace("beta.1","beta.1/..")) }.isFailure)
    }
}
