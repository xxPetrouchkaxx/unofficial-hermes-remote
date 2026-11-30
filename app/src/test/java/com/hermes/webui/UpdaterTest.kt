package com.hermes.webui

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class UpdaterTest {
    private fun json(tag: String = "v2.5.0", draft: Boolean = false, pre: Boolean = false,
                     apk: String = "https://github.com/xxPetrouchkaxx/unofficial-hermes-remote/releases/download/v2.5.0/hermes-remote-2.5.0.apk",
                     sha: String = "https://github.com/xxPetrouchkaxx/unofficial-hermes-remote/releases/download/v2.5.0/hermes-remote-2.5.0.apk.sha256",
                     apkName: String = "hermes-remote-2.5.0.apk") = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$pre,"assets":[
          {"name":"$apkName","browser_download_url":"$apk"},
          {"name":"hermes-remote-2.5.0.apk.sha256","browser_download_url":"$sha"}]}"""

    @Test fun newerVersionsAreDetected() {
        assertTrue(Updater.isNewer("2.5.0", "2.4.2"))
        assertTrue(Updater.isNewer("v2.4.3", "2.4.2"))
        assertTrue(Updater.isNewer("3.0", "2.9.9"))
        assertTrue(Updater.isNewer("2.10.0", "2.9.0"))     // numeric, not alphabetical
        assertFalse(Updater.isNewer("2.4.2", "2.4.2"))
        assertFalse(Updater.isNewer("2.4.1", "2.4.2"))
        assertFalse(Updater.isNewer("2.4", "2.4.0"))
    }

    @Test fun unparsableVersionsNeverTriggerAnUpdate() {
        assertFalse(Updater.isNewer("2.5.0-rc1", "2.4.2"))
        assertFalse(Updater.isNewer("latest", "2.4.2"))
        assertFalse(Updater.isNewer("", "2.4.2"))
        assertFalse(Updater.isNewer("2.5.0", "dev"))
        assertNull(Updater.versionParts("1..2"))
    }

    @Test fun checksumFileFormats() {
        val h = "ab".repeat(32)
        assertEquals(h, Updater.parseSha256("$h  hermes-remote-2.5.0.apk\n"))
        assertEquals(h, Updater.parseSha256(h.uppercase()))
        assertNull(Updater.parseSha256("ab".repeat(31)))
        assertNull(Updater.parseSha256("ab".repeat(33)))   // longer hex run is not a SHA-256
        assertNull(Updater.parseSha256(""))
    }

    @Test fun releaseWithApkAndChecksumIsParsed() {
        val r = Updater.parseRelease(json())!!
        assertEquals("2.5.0", r.version)
        assertTrue(r.apkUrl.endsWith("hermes-remote-2.5.0.apk"))
        assertTrue(r.shaUrl.endsWith("hermes-remote-2.5.0.apk.sha256"))
    }

    @Test fun draftsPreReleasesAndIncompleteReleasesAreIgnored() {
        assertNull(Updater.parseRelease(json(draft = true)))
        assertNull(Updater.parseRelease(json(pre = true)))
        assertNull(Updater.parseRelease(json(apkName = "other.apk")))
        assertNull(Updater.parseRelease(json(tag = "nightly")))
        assertNull(Updater.parseRelease("{\"tag_name\":\"v2.5.0\"}"))
        assertNull(Updater.parseRelease("not json"))
    }

    @Test fun renamedOwnerIsStillTrusted() {
        // After the account rename GitHub serves the new owner in every asset URL; an old owner must keep working too.
        for (owner in listOf("xxPetrouchkaxx", "yuttan", "someone-new")) {
            val base = "https://github.com/$owner/unofficial-hermes-remote/releases/download/v2.5.0"
            assertNotNull(owner, Updater.parseRelease(json(apk = "$base/hermes-remote-2.5.0.apk", sha = "$base/hermes-remote-2.5.0.apk.sha256")))
        }
    }

    @Test fun downloadsOutsideTheProjectAreRefused() {
        assertNull(Updater.parseRelease(json(apk = "https://evil.example/hermes-remote-2.5.0.apk")))
        assertNull(Updater.parseRelease(json(apk = "http://github.com/xxPetrouchkaxx/unofficial-hermes-remote/releases/download/v2.5.0/hermes-remote-2.5.0.apk")))
        assertNull(Updater.parseRelease(json(sha = "https://github.com/someone/else/releases/download/v2.5.0/hermes-remote-2.5.0.apk.sha256")))
        assertNull(Updater.parseRelease(json(apk = "https://github.com.evil.example/yuttan/unofficial-hermes-remote/releases/download/v2.5.0/hermes-remote-2.5.0.apk")))
        // Debug builds pointed at a local test server skip the host check.
        assertNotNull(Updater.parseRelease(json(apk = "http://localhost:9130/a.apk", sha = "http://localhost:9130/a.sha256"), restrictHosts = false))
    }
}
