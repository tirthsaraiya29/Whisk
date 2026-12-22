package com.whisk.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val name: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSize: Long,
    val apkFileName: String,
    val sha256Hash: String?,
) {
    companion object {
        private val SHA256_REGEX = Regex("(?i)\\b[a-f0-9]{64}\\b")
        private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parseFromJson(jsonString: String, sha256AssetContent: String? = null): GitHubReleaseInfo {
            val root = jsonParser.parseToJsonElement(jsonString).jsonObject

            val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: ""
            val rawName = root["name"]?.jsonPrimitive?.contentOrNull ?: ""
            val name = if (rawName.isBlank()) tagName else rawName
            val body = root["body"]?.jsonPrimitive?.contentOrNull ?: ""
            val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull ?: ""
            val cleanVersion = tagName.trim().removePrefix("v").removePrefix("V")

            var apkUrl: String? = null
            var apkSize = 0L
            var apkName = "whisk-$cleanVersion.apk"
            var sha256FromAssets: String? = null

            val assets = root["assets"]?.jsonArray
            if (assets != null) {
                for (element in assets) {
                    val assetObj = element.jsonObject
                    val assetName = assetObj["name"]?.jsonPrimitive?.contentOrNull ?: ""
                    val downloadUrl = assetObj["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: ""
                    val size = assetObj["size"]?.jsonPrimitive?.longOrNull ?: 0L

                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = downloadUrl.ifBlank { null }
                        apkSize = size
                        if (assetName.isNotBlank()) {
                            apkName = assetName
                        }
                    } else if (assetName.endsWith(".sha256", ignoreCase = true)) {
                        val hashInName = SHA256_REGEX.find(assetName)?.value
                        if (hashInName != null) {
                            sha256FromAssets = hashInName
                        }
                    }
                }
            }

            val sha256Hash = sha256AssetContent?.let { SHA256_REGEX.find(it)?.value }
                ?: sha256FromAssets
                ?: SHA256_REGEX.find(body)?.value

            return GitHubReleaseInfo(
                tagName = tagName,
                versionName = cleanVersion,
                name = name,
                releaseNotes = body,
                htmlUrl = htmlUrl,
                apkDownloadUrl = apkUrl,
                apkSize = apkSize,
                apkFileName = apkName,
                sha256Hash = sha256Hash?.lowercase(),
            )
        }
    }
}
