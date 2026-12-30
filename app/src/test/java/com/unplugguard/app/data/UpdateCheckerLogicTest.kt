package com.unplugguard.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerLogicTest {

    @Test
    fun compareVersions_handlesPrefixesMultiDigitAndPrereleases() {
        assertTrue(UpdateCheckerLogic.compareVersions("1.2.0", "1.3.0") > 0)
        assertTrue(UpdateCheckerLogic.compareVersions("v1.2.0", "v1.10.0") > 0)
        assertEquals(0, UpdateCheckerLogic.compareVersions("v1.3.0", "1.3.0"))
        assertTrue(UpdateCheckerLogic.compareVersions("1.4.0", "1.3.9") < 0)
        assertTrue(UpdateCheckerLogic.compareVersions("1.3.0-beta1", "1.3.0") > 0)
        assertTrue(UpdateCheckerLogic.compareVersions("1.3.0", "1.3.0-2") < 0)
        assertTrue(UpdateCheckerLogic.isUpdateAvailable("1.2.0", "v1.3.0"))
        assertFalse(UpdateCheckerLogic.isUpdateAvailable("1.3.0", "v1.3.0"))
    }

    @Test
    fun isValidStrictSemver_rejectsPathInjectionAndJunk() {
        assertTrue(UpdateCheckerLogic.isValidStrictSemver("v1.3.0"))
        assertTrue(UpdateCheckerLogic.isValidStrictSemver("1.10.2"))
        assertFalse(UpdateCheckerLogic.isValidStrictSemver("v1.3.0/../../evil"))
        assertFalse(UpdateCheckerLogic.isValidStrictSemver("v1.3.0?foo=bar"))
        assertFalse(UpdateCheckerLogic.isValidStrictSemver("vv1.3.0"))
        assertFalse(UpdateCheckerLogic.isValidStrictSemver("1.3.0-beta1"))
    }

    @Test
    fun isAllowedUrl_enforcesHttpsRepoPathNoUserInfoAndPort443() {
        assertTrue(UpdateCheckerLogic.isAllowedUrl("https://api.github.com/repos/Ishan-K9868/UnplugGuard/releases/latest"))
        assertTrue(UpdateCheckerLogic.isAllowedUrl("https://github.com/Ishan-K9868/UnplugGuard/releases/download/v1.3.0/app.apk"))
        assertTrue(UpdateCheckerLogic.isAllowedUrl("https://raw.githubusercontent.com/Ishan-K9868/UnplugGuard/main/releases/UnplugGuard-v1.3.0-release.apk"))
        assertTrue(UpdateCheckerLogic.isAllowedUrl("https://objects.githubusercontent.com/some/path/app.apk"))
        assertTrue(UpdateCheckerLogic.isAllowedUrl("https://release-assets.githubusercontent.com/some/path/app.apk"))

        assertFalse(UpdateCheckerLogic.isAllowedUrl("http://github.com/Ishan-K9868/UnplugGuard/releases/latest"))
        assertFalse(UpdateCheckerLogic.isAllowedUrl("https://github.com/evil-user/evil-repo/releases/download/v1/app.apk"))
        assertFalse(UpdateCheckerLogic.isAllowedUrl("https://raw.githubusercontent.com/evil-user/UnplugGuard/main/releases/app.apk"))
        assertFalse(UpdateCheckerLogic.isAllowedUrl("https://user@github.com/Ishan-K9868/UnplugGuard/releases/latest"))
        assertFalse(UpdateCheckerLogic.isAllowedUrl("https://github.com:8443/Ishan-K9868/UnplugGuard/releases/latest"))
        assertFalse(UpdateCheckerLogic.isAllowedUrl("https://evil.example.com/app.apk"))
        assertFalse(UpdateCheckerLogic.isAllowedUrl("file:///sdcard/app.apk"))
    }

    @Test
    fun pickBestApkAsset_prefersTrustedReleaseApk() {
        val debug = ReleaseAsset("UnplugGuard-debug.apk", "https://github.com/Ishan-K9868/UnplugGuard/releases/download/v1.3.0/UnplugGuard-debug.apk", 100L)
        val release = ReleaseAsset("UnplugGuard-v1.3.0-release.apk", "https://github.com/Ishan-K9868/UnplugGuard/releases/download/v1.3.0/UnplugGuard-v1.3.0-release.apk", 200L)
        val otherRepo = ReleaseAsset("UnplugGuard-release.apk", "https://github.com/other/repo/releases/download/v1.3.0/app.apk", 300L)
        val txt = ReleaseAsset("checksums.txt", "https://github.com/Ishan-K9868/UnplugGuard/releases/download/v1.3.0/checksums.txt", 10L)

        assertEquals(release, UpdateCheckerLogic.pickBestApkAsset(listOf(otherRepo, txt, debug, release)))
        assertEquals(debug, UpdateCheckerLogic.pickBestApkAsset(listOf(otherRepo, txt, debug)))
        assertNull(UpdateCheckerLogic.pickBestApkAsset(listOf(otherRepo, txt)))
    }
}
