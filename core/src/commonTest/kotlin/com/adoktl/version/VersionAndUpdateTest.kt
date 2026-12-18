package com.adoktl.version

import com.adoktl.resources.XmlStringsParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VersionAndUpdateTest {

    @Test
    fun parsesVersionWithoutLeadingVAndSeparatesBetaChannel() {
        val beta = AppVersionInfo.parseTag("2.6.5-beta2")
        assertEquals("2.6.5", beta.coreVersion)
        assertEquals(ReleaseChannel.BETA, beta.channel)
        assertEquals(2, beta.preNumber)
        assertEquals("2.6.5 beta 2", beta.displayVersion)

        val strippedV = AppVersionInfo.parseTag("v0.1.0-beta28")
        assertEquals("0.1.0", strippedV.coreVersion)
        assertEquals(ReleaseChannel.BETA, strippedV.channel)
        assertEquals(28, strippedV.preNumber)
        assertEquals("0.1.0 beta 28", strippedV.displayVersion)

        val stable = AppVersionInfo.parseTag("2.6.5")
        assertEquals("2.6.5", stable.coreVersion)
        assertEquals(ReleaseChannel.STABLE, stable.channel)
        assertEquals(null, stable.preNumber)
        assertEquals("2.6.5", stable.displayVersion)

        assertTrue(stable > beta)
        assertTrue(AppVersionInfo.parseTag("2.6.5-beta3") > beta)
    }

    @Test
    fun stableIgnoresBetaUpdatesWhileBetaReceivesBoth() {
        val releases = listOf(
            GitHubReleaseDto(tagName = "2.7.0-beta1", prerelease = true, htmlUrl = "https://example.com/2.7.0-beta1"),
            GitHubReleaseDto(tagName = "2.6.5", prerelease = false, htmlUrl = "https://example.com/2.6.5"),
            GitHubReleaseDto(tagName = "2.6.5-beta2", prerelease = true, htmlUrl = "https://example.com/2.6.5-beta2")
        )

        val stableCur = AppVersionInfo.parseTag("2.6.5")
        val stableCheck = UpdateChecker.evaluateReleases(releases, stableCur)
        assertIs<UpdateCheckResult.UpToDate>(stableCheck)

        val betaCur = AppVersionInfo.parseTag("2.6.5-beta2")
        val betaCheck = UpdateChecker.evaluateReleases(releases, betaCur)
        val avail = assertIs<UpdateCheckResult.UpdateAvailable>(betaCheck)
        assertEquals("2.7.0 beta 1", avail.latest.displayVersion)

        val stableUpgradeCheck = UpdateChecker.evaluateReleases(
            listOf(GitHubReleaseDto(tagName = "2.6.5", prerelease = false)),
            betaCur
        )
        val stableAvail = assertIs<UpdateCheckResult.UpdateAvailable>(stableUpgradeCheck)
        assertEquals("2.6.5", stableAvail.latest.displayVersion)
    }

    @Test
    fun parsesAndFormatsAndroidXmlStringsCleanly() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="greeting">Hello &amp; Welcome\nIt\'s %1${'$'}s #%2${'$'}d</string>
            </resources>
        """.trimIndent()
        val map = XmlStringsParser.parse(xml)
        val raw = map["greeting"]!!
        assertEquals("Hello & Welcome\nIt's ADOKTL #3", XmlStringsParser.format(raw, "ADOKTL", 3))
    }
}
