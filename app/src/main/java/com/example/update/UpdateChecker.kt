package com.example.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo, val currentVersion: String) : UpdateCheckResult
    data class UpToDate(val latestTag: String, val currentVersion: String, val releasePageUrl: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object UpdateChecker {
    const val RELEASES_PAGE_URL = "https://github.com/98654561111/web2apk/releases/"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/98654561111/web2apk/releases/latest"
    private const val ALL_RELEASES_API = "https://api.github.com/repos/98654561111/web2apk/releases?per_page=1"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000

    suspend fun checkForUpdates(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val latestResponse = fetchJson(LATEST_RELEASE_API)
            val releaseObj: JSONObject? = when {
                latestResponse.first == 200 -> JSONObject(latestResponse.second)
                latestResponse.first == 404 -> {
                    val listResponse = fetchJson(ALL_RELEASES_API)
                    if (listResponse.first == 200) {
                        val arr = JSONArray(listResponse.second)
                        if (arr.length() > 0) arr.optJSONObject(0) else null
                    } else {
                        null
                    }
                }
                else -> return@withContext UpdateCheckResult.Error(
                    "GitHub API returned HTTP ${latestResponse.first}"
                )
            }

            if (releaseObj == null) {
                return@withContext UpdateCheckResult.UpToDate(
                    latestTag = "v${normalizeVersion(currentVersion)}",
                    currentVersion = currentVersion,
                    releasePageUrl = RELEASES_PAGE_URL
                )
            }

            val release = parseReleaseJson(releaseObj)
            if (isNewerVersion(release.tagName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(
                    release = release,
                    currentVersion = currentVersion
                )
            } else {
                UpdateCheckResult.UpToDate(
                    latestTag = release.tagName.ifBlank { "v${normalizeVersion(currentVersion)}" },
                    currentVersion = currentVersion,
                    releasePageUrl = release.releasePageUrl
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Unable to reach GitHub Releases")
        }
    }

    internal fun parseReleaseJson(obj: JSONObject): ReleaseInfo {
        val tagName = obj.optString("tag_name", "").trim()
        val name = obj.optString("name", "").trim().ifEmpty { tagName.ifEmpty { "New Release" } }
        val body = obj.optString("body", "").trim()
        val htmlUrl = obj.optString("html_url", "").trim().ifEmpty { RELEASES_PAGE_URL }

        var apkUrl: String? = null
        var apkName: String? = null
        var apkSize = 0L

        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (assetName.endsWith(".apk", ignoreCase = true) && downloadUrl.startsWith("https://")) {
                    apkUrl = downloadUrl
                    apkName = assetName
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
        }

        return ReleaseInfo(
            tagName = tagName,
            title = name,
            releaseNotes = body,
            releasePageUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkFileName = apkName,
            apkSizeBytes = apkSize
        )
    }

    internal fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
    }

    internal fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseNumericParts(remoteTag)
        val currentParts = parseNumericParts(currentVersion)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun parseNumericParts(raw: String): List<Int> {
        val clean = normalizeVersion(raw)
        if (clean.isEmpty()) return emptyList()
        return clean.split('.').mapNotNull { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }

    private fun fetchJson(urlString: String): Pair<Int, String> {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Web2APK-Android")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            code to body
        } finally {
            conn.disconnect()
        }
    }
}
