package com.example.generator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.example.data.ProjectValidator
import com.example.ui.components.ProjectIconStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import kotlin.math.min

data class WebsiteIconResult(
    val success: Boolean,
    val sourceUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val error: String? = null
)

object WebsiteIconFetcher {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private const val CONNECT_TIMEOUT_MS = 4500
    private const val READ_TIMEOUT_MS = 5500
    private const val MAX_HTML_BYTES = 131_072
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

    suspend fun fetchAndSaveIcon(
        context: Context,
        rawUrl: String,
        projectKey: String
    ): WebsiteIconResult = withContext(Dispatchers.IO) {
        val (bitmap, meta) = fetchBestIconBitmap(rawUrl)
        val chosen = bitmap ?: return@withContext meta

        val normalizedIcon = normalizeToSquareAppIcon(chosen, 512)
        val origW = chosen.width
        val origH = chosen.height
        if (normalizedIcon !== chosen) chosen.recycle()

        val saved = ProjectIconStorage.saveBitmapIcon(context, projectKey, normalizedIcon)
        normalizedIcon.recycle()

        if (saved) {
            WebsiteIconResult(
                success = true,
                sourceUrl = meta.sourceUrl,
                width = origW,
                height = origH
            )
        } else {
            WebsiteIconResult(false, error = "Failed to save fetched icon")
        }
    }

    suspend fun fetchAndSaveSiteIcon(
        context: Context,
        rawUrl: String,
        projectKey: String,
        siteKey: String,
        targetSizePx: Int = 128
    ): WebsiteIconResult = withContext(Dispatchers.IO) {
        val (bitmap, meta) = fetchBestIconBitmap(rawUrl)
        val chosen = bitmap ?: return@withContext meta

        val normalizedIcon = normalizeToSquareAppIcon(chosen, targetSizePx)
        val origW = chosen.width
        val origH = chosen.height
        if (normalizedIcon !== chosen) chosen.recycle()

        val saved = ProjectIconStorage.saveSiteBitmapIcon(context, projectKey, siteKey, normalizedIcon)
        normalizedIcon.recycle()

        if (saved) {
            WebsiteIconResult(
                success = true,
                sourceUrl = meta.sourceUrl,
                width = origW,
                height = origH
            )
        } else {
            WebsiteIconResult(false, error = "Failed to save fetched site icon")
        }
    }

    private fun fetchBestIconBitmap(rawUrl: String): Pair<Bitmap?, WebsiteIconResult> {
        val normalized = ProjectValidator.normalizeUrl(rawUrl)
        val uri = runCatching { URI(normalized) }.getOrNull()
        val host = uri?.host?.takeIf { it.isNotBlank() }
            ?: return null to WebsiteIconResult(false, error = "Invalid website URL")
        val scheme = uri.scheme?.takeIf { it == "http" || it == "https" } ?: "https"
        val origin = "$scheme://$host"

        val candidates = LinkedHashSet<String>()

        // 1. Try parsing HTML <head> for apple-touch-icon, high-res link icons, and og:image
        val html = fetchTextSnippet(normalized)
        if (!html.isNullOrBlank()) {
            val discovered = extractIconUrlsFromHtml(html, normalized)
            candidates.addAll(discovered)
        }

        // 2. Reliable standard & high-res fallbacks
        candidates.add("$origin/apple-touch-icon.png")
        candidates.add("$origin/apple-touch-icon-precomposed.png")
        val encodedHost = runCatching { URLEncoder.encode(host, "UTF-8") }.getOrDefault(host)
        candidates.add("https://www.google.com/s2/favicons?domain=$encodedHost&sz=256")
        candidates.add("$origin/favicon.ico")

        var bestBitmap: Bitmap? = null
        var bestSource = ""

        for (candidate in candidates) {
            if (candidate.endsWith(".svg", ignoreCase = true) ||
                candidate.contains(".svg?", ignoreCase = true)
            ) {
                continue
            }
            val bitmap = downloadBitmap(candidate) ?: continue
            if (bitmap.width < 16 || bitmap.height < 16) {
                bitmap.recycle()
                continue
            }
            if (bitmap.width >= 64 && bitmap.height >= 64) {
                bestBitmap?.recycle()
                bestBitmap = bitmap
                bestSource = candidate
                break
            }
            if (bestBitmap == null || (bitmap.width * bitmap.height) > (bestBitmap.width * bestBitmap.height)) {
                bestBitmap?.recycle()
                bestBitmap = bitmap
                bestSource = candidate
            } else {
                bitmap.recycle()
            }
        }

        val chosen = bestBitmap ?: return null to WebsiteIconResult(
            success = false,
            error = "Could not fetch an icon image from $host"
        )
        return chosen to WebsiteIconResult(
            success = true,
            sourceUrl = bestSource,
            width = chosen.width,
            height = chosen.height
        )
    }

    private fun extractIconUrlsFromHtml(html: String, baseUrl: String): List<String> {
        val touchIcons = mutableListOf<Pair<Int, String>>()
        val standardIcons = mutableListOf<Pair<Int, String>>()
        val metaImages = mutableListOf<String>()

        val linkTagRegex = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
        val metaTagRegex = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)

        for (match in linkTagRegex.findAll(html)) {
            val tag = match.value
            val rel = extractAttr(tag, "rel")?.lowercase().orEmpty()
            val href = extractAttr(tag, "href")?.trim().orEmpty()
            if (href.isEmpty() || href.startsWith("data:", ignoreCase = true)) continue

            val resolved = resolveUrl(baseUrl, href) ?: continue
            val sizeScore = parseSizeScore(extractAttr(tag, "sizes"))
            when {
                rel.contains("apple-touch-icon") -> touchIcons.add(sizeScore to resolved)
                rel.contains("icon") -> standardIcons.add(sizeScore to resolved)
            }
        }

        for (match in metaTagRegex.findAll(html)) {
            val tag = match.value
            val prop = (extractAttr(tag, "property") ?: extractAttr(tag, "name"))?.lowercase().orEmpty()
            if (prop == "og:image" || prop == "twitter:image" || prop == "msapplication-tileimage") {
                val content = extractAttr(tag, "content")?.trim().orEmpty()
                if (content.isNotEmpty() && !content.startsWith("data:", ignoreCase = true)) {
                    resolveUrl(baseUrl, content)?.let { metaImages.add(it) }
                }
            }
        }

        return buildList {
            addAll(touchIcons.sortedByDescending { it.first }.map { it.second })
            addAll(standardIcons.sortedByDescending { it.first }.map { it.second })
            addAll(metaImages)
        }
    }

    private fun extractAttr(tag: String, attrName: String): String? {
        val pattern = Regex(
            """\b$attrName\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
            RegexOption.IGNORE_CASE
        )
        val m = pattern.find(tag) ?: return null
        return m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.groupValues[3] } }
    }

    private fun parseSizeScore(sizes: String?): Int {
        if (sizes.isNullOrBlank()) return 0
        val nums = Regex("(\\d+)x(\\d+)", RegexOption.IGNORE_CASE).findAll(sizes)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .maxOrNull()
        return nums ?: 0
    }

    private fun resolveUrl(baseUrl: String, href: String): String? {
        return runCatching {
            val clean = href.replace("&amp;", "&").trim()
            if (clean.startsWith("//")) {
                val scheme = URI(baseUrl).scheme ?: "https"
                "$scheme:$clean"
            } else {
                URL(URL(baseUrl), clean).toString()
            }
        }.getOrNull()
    }

    private fun fetchTextSnippet(urlStr: String): String? {
        return runCatching {
            val conn = openConnectionFollowingRedirects(urlStr) ?: return null
            try {
                if (conn.responseCode !in 200..299) return null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                conn.inputStream.use { input ->
                    while (total < MAX_HTML_BYTES) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                    }
                }
                out.toString(Charsets.UTF_8.name())
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun downloadBitmap(urlStr: String): Bitmap? {
        return runCatching {
            val conn = openConnectionFollowingRedirects(urlStr) ?: return null
            try {
                if (conn.responseCode !in 200..299) return null
                val contentType = conn.contentType?.lowercase().orEmpty()
                if (contentType.contains("svg") || contentType.contains("text/html")) return null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                conn.inputStream.use { input ->
                    while (total < MAX_IMAGE_BYTES) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        total += read
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun openConnectionFollowingRedirects(initialUrl: String): HttpURLConnection? {
        var currentUrl = initialUrl
        repeat(4) {
            val conn = (URL(currentUrl).openConnection() as? HttpURLConnection) ?: return null
            conn.instanceFollowRedirects = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "image/webp,image/png,image/jpeg,image/*,*/*;q=0.8")
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return null
                currentUrl = resolveUrl(currentUrl, location) ?: return null
            } else {
                return conn
            }
        }
        return null
    }

    private fun normalizeToSquareAppIcon(source: Bitmap, targetSize: Int): Bitmap {
        val output = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val side = min(source.width, source.height)
        val srcLeft = (source.width - side) / 2
        val srcTop = (source.height - side) / 2
        val srcRect = Rect(srcLeft, srcTop, srcLeft + side, srcTop + side)

        // Check if image has transparency; if transparent favicon, draw on crisp white tile with subtle breathing room
        val hasAlpha = source.hasAlpha() && hasTransparentCorners(source)
        if (hasAlpha) {
            canvas.drawColor(Color.WHITE)
            val pad = (targetSize * 0.12f).toInt()
            val dstRect = Rect(pad, pad, targetSize - pad, targetSize - pad)
            canvas.drawBitmap(source, srcRect, dstRect, paint)
        } else {
            val dstRect = Rect(0, 0, targetSize, targetSize)
            canvas.drawBitmap(source, srcRect, dstRect, paint)
        }
        return output
    }

    private fun hasTransparentCorners(bitmap: Bitmap): Boolean {
        if (bitmap.width < 2 || bitmap.height < 2) return false
        val corners = listOf(
            bitmap.getPixel(0, 0),
            bitmap.getPixel(bitmap.width - 1, 0),
            bitmap.getPixel(0, bitmap.height - 1),
            bitmap.getPixel(bitmap.width - 1, bitmap.height - 1)
        )
        return corners.any { Color.alpha(it) < 200 }
    }
}
