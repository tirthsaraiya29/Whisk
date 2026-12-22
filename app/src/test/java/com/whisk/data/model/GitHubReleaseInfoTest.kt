package com.whisk.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseInfoTest {

    @Test
    fun testParseReleaseJsonWithApkAssetAndBodySha256() {
        val sampleJson = """
            {
              "tag_name": "v2.1.0",
              "name": "Whisk v2.1.0 Release",
              "body": "Bugfixes and new features.\n\nSHA-256: e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
              "html_url": "https://github.com/tirthsaraiya29/Whisk/releases/tag/v2.1.0",
              "assets": [
                {
                  "name": "whisk-v2.1.0.apk",
                  "browser_download_url": "https://github.com/tirthsaraiya29/Whisk/releases/download/v2.1.0/whisk-v2.1.0.apk",
                  "size": 15485760
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseInfo.parseFromJson(sampleJson)

        assertEquals("v2.1.0", info.tagName)
        assertEquals("2.1.0", info.versionName)
        assertEquals("Whisk v2.1.0 Release", info.name)
        assertEquals("https://github.com/tirthsaraiya29/Whisk/releases/download/v2.1.0/whisk-v2.1.0.apk", info.apkDownloadUrl)
        assertEquals(15485760L, info.apkSize)
        assertEquals("whisk-v2.1.0.apk", info.apkFileName)
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", info.sha256Hash)
    }

    @Test
    fun testParseReleaseJsonMissingApkAsset() {
        val sampleJson = """
            {
              "tag_name": "v2.1.0",
              "name": "Draft Release",
              "body": "No assets attached yet.",
              "html_url": "https://github.com/tirthsaraiya29/Whisk/releases/tag/v2.1.0",
              "assets": []
            }
        """.trimIndent()

        val info = GitHubReleaseInfo.parseFromJson(sampleJson)

        assertEquals("v2.1.0", info.tagName)
        assertNull(info.apkDownloadUrl)
        assertEquals(0L, info.apkSize)
        assertNull(info.sha256Hash)
    }

    @Test
    fun testParseReleaseJsonWithSha256AssetContent() {
        val sampleJson = """
            {
              "tag_name": "2.0.1",
              "name": "Whisk 2.0.1",
              "body": "Release without hash in body",
              "html_url": "https://github.com/tirthsaraiya29/Whisk/releases/tag/2.0.1",
              "assets": [
                {
                  "name": "whisk-2.0.1.apk",
                  "browser_download_url": "https://github.com/tirthsaraiya29/Whisk/releases/download/2.0.1/whisk-2.0.1.apk",
                  "size": 12000000
                },
                {
                  "name": "whisk-2.0.1.apk.sha256",
                  "browser_download_url": "https://github.com/tirthsaraiya29/Whisk/releases/download/2.0.1/whisk-2.0.1.apk.sha256",
                  "size": 64
                }
              ]
            }
        """.trimIndent()

        val sha256Content = "4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b7c6d5e4f3a  whisk-2.0.1.apk"
        val info = GitHubReleaseInfo.parseFromJson(sampleJson, sha256AssetContent = sha256Content)

        assertNotNull(info.apkDownloadUrl)
        assertEquals("4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b7c6d5e4f3a", info.sha256Hash)
    }
}
