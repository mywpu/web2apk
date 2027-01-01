package com.example.generator

import android.content.Context
import com.example.data.AppOrientation
import com.example.data.DomainRoutingHelper
import com.example.data.GroupedSite
import com.example.data.ProjectValidator
import com.example.data.WebAppProject
import com.example.ui.components.ProjectIconStorage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Builds a complete, aligned, cryptographically signed (v1 + APK Signature Scheme v2)
 * standalone Android .apk directly on-device from the bundled web2apk_template.apk,
 * embedding the user's website URL, settings, custom package ID, app name, and website icon PNG.
 */
object ApkBuilder {

    private const val TEMPLATE_ASSET_NAME = "web2apk_template.apk"
    private const val ENTRY_MANIFEST = "AndroidManifest.xml"
    private const val ENTRY_RESOURCES = "resources.arsc"
    private const val ENTRY_DEX = "classes.dex"
    private const val ENTRY_CONFIG = "assets/webapp_config.json"
    private const val ENTRY_ICON = "res/drawable-nodpi-v4/ic_launcher.png"
    private const val ENTRY_ICON_ROUND = "res/drawable-nodpi-v4/ic_launcher_round.png"

    fun apkFileName(project: WebAppProject): String {
        val slug = AndroidProjectGenerator.slugify(project.appName)
        val ver = project.versionName.trim().ifEmpty { "1.0.0" }.replace(Regex("[^a-zA-Z0-9._-]"), "")
        return "${slug}-v${ver}.apk"
    }

    fun buildSignedApk(
        context: Context,
        project: WebAppProject,
        outputStream: OutputStream
    ): Pair<Int, Long> {
        val templateBytes = context.assets.open(TEMPLATE_ASSET_NAME).use { it.readBytes() }
        val projectKey = project.id.ifBlank { "draft_current" }
        val squareIconPng = ProjectIconStorage.loadOrRenderSquareIconPng(
            context = context,
            projectKey = projectKey,
            appName = project.appName,
            iconBgHex = project.iconBgHex,
            sizePx = 512
        )
        val roundIconPng = ProjectIconStorage.createCircularIconPng(squareIconPng, 512)
        val siteIconAssets = collectSiteIconAssets(context, project, projectKey)
        val identity = ApkSigner.loadOrCreateIdentity(File(context.filesDir, "apk_signing"))

        val (entryCount, signedApkBytes) = buildSignedApkBytes(
            templateApkBytes = templateBytes,
            project = project,
            squareIconPng = squareIconPng,
            roundIconPng = roundIconPng,
            identity = identity,
            extraAssets = siteIconAssets
        )

        outputStream.write(signedApkBytes)
        outputStream.flush()
        return entryCount to signedApkBytes.size.toLong()
    }

    internal fun collectSiteIconAssets(
        context: Context,
        project: WebAppProject,
        projectKey: String
    ): Map<String, ByteArray> {
        if (!project.groupedSitesEnabled || project.groupedSites.isEmpty()) return emptyMap()
        val map = LinkedHashMap<String, ByteArray>()
        project.groupedSites.take(12).forEachIndexed { idx, wire ->
            val site = GroupedSite.fromWire(wire, idx)
            val bytes = ProjectIconStorage.loadSiteIconPngBytes(context, projectKey, site.effectiveIconKey(idx))
            if (bytes != null && bytes.isNotEmpty()) {
                map["site_icons/site_$idx.png"] = bytes
            }
        }
        return map
    }

    internal fun buildSignedApkBytes(
        templateApkBytes: ByteArray,
        project: WebAppProject,
        squareIconPng: ByteArray,
        roundIconPng: ByteArray,
        identity: ApkSigner.SigningIdentity,
        extraAssets: Map<String, ByteArray> = emptyMap()
    ): Pair<Int, ByteArray> {
        val templateEntries = readZipEntries(templateApkBytes)

        val safePkg = project.packageName.trim().ifEmpty { "com.studio.webapp" }
        val safeName = project.appName.trim().ifEmpty { "Web App" }
        val safeVerName = project.versionName.trim().ifEmpty { "1.0.0" }
        val safeVerCode = project.versionCode.coerceIn(1L, 2_000_000_000L).toInt()
        val orientation = AppOrientation.fromWire(project.orientation)

        val origManifest = requireNotNull(templateEntries[ENTRY_MANIFEST]) {
            "Template APK missing AndroidManifest.xml"
        }
        val origResources = requireNotNull(templateEntries[ENTRY_RESOURCES]) {
            "Template APK missing resources.arsc"
        }

        val patchedManifest = AxmlEditor.patchManifest(
            axmlBytes = origManifest,
            newPackageName = safePkg,
            newAppName = safeName,
            newVersionName = safeVerName,
            newVersionCode = safeVerCode,
            orientation = orientation
        )
        val patchedResources = AxmlEditor.patchResourcesArsc(origResources, safePkg)
        val configJsonBytes = buildConfigJson(project, extraAssets.keys).toByteArray(Charsets.UTF_8)

        val classesDex = requireNotNull(templateEntries[ENTRY_DEX]) {
            "Template APK missing classes.dex"
        }

        // Assemble final entry list:
        // Store resources.arsc, classes.dex, and PNG icons uncompressed & 4-byte aligned
        // so ART can mmap classes.dex and AssetManager can mmap resources.arsc directly (API 24-36).
        val payloadEntries = mutableListOf<ApkEntrySpec>()
        payloadEntries.add(ApkEntrySpec(ENTRY_RESOURCES, patchedResources, stored = true))
        payloadEntries.add(ApkEntrySpec(ENTRY_DEX, classesDex, stored = true))
        payloadEntries.add(ApkEntrySpec(ENTRY_ICON, squareIconPng, stored = true))
        payloadEntries.add(ApkEntrySpec(ENTRY_ICON_ROUND, roundIconPng, stored = true))
        payloadEntries.add(ApkEntrySpec(ENTRY_MANIFEST, patchedManifest, stored = false))
        payloadEntries.add(ApkEntrySpec(ENTRY_CONFIG, configJsonBytes, stored = false))
        extraAssets.forEach { (relPath, bytes) ->
            val normalizedRel = relPath.trimStart('/')
            payloadEntries.add(ApkEntrySpec("assets/$normalizedRel", bytes, stored = false))
        }

        // Copy any remaining non-overridden template entries
        val overridden = setOf(
            ENTRY_RESOURCES,
            ENTRY_DEX,
            ENTRY_ICON,
            ENTRY_ICON_ROUND,
            ENTRY_MANIFEST,
            ENTRY_CONFIG
        ) + extraAssets.keys.map { "assets/${it.trimStart('/')}" }
        templateEntries.forEach { (name, bytes) ->
            if (name !in overridden && !name.startsWith("META-INF/")) {
                payloadEntries.add(ApkEntrySpec(name, bytes, stored = false))
            }
        }

        // Generate JAR v1 signatures over all payload entries
        val v1Entries = ApkSigner.generateV1SignatureEntries(
            entries = payloadEntries.map { it.name to it.data },
            identity = identity
        )

        val allEntries = payloadEntries + v1Entries.map { (name, bytes) ->
            ApkEntrySpec(name, bytes, stored = false)
        }

        // Write 4-byte aligned ZIP
        val v1SignedApk = writeAlignedZip(allEntries)

        // Apply APK Signature Scheme v2 block
        val v2SignedApk = ApkSigner.applyApkSignatureSchemeV2(v1SignedApk, identity)
        return allEntries.size to v2SignedApk
    }

    private data class ApkEntrySpec(
        val name: String,
        val data: ByteArray,
        val stored: Boolean
    )

    private fun writeAlignedZip(entries: List<ApkEntrySpec>): ByteArray {
        val baos = CountingByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for (spec in entries) {
                val entry = ZipEntry(spec.name)
                entry.time = 1704067200000L // Deterministic DOS time (2024-01-01 UTC) safe in all timezones
                if (spec.stored) {
                    entry.method = ZipEntry.STORED
                    entry.size = spec.data.size.toLong()
                    entry.compressedSize = spec.data.size.toLong()
                    val crc = CRC32().apply { update(spec.data) }.value
                    entry.crc = crc

                    // Local file header is 30 bytes + filename bytes + extra bytes.
                    // Add 0..3 padding bytes in extra so entry data starts on a 4-byte boundary.
                    val nameBytesLen = spec.name.toByteArray(Charsets.UTF_8).size
                    val dataStartWithoutExtra = baos.bytesWritten + 30 + nameBytesLen
                    val pad = (4 - (dataStartWithoutExtra % 4)) % 4
                    if (pad > 0) {
                        entry.extra = ByteArray(pad)
                    }
                } else {
                    entry.method = ZipEntry.DEFLATED
                }
                zos.putNextEntry(entry)
                zos.write(spec.data)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun readZipEntries(zipBytes: ByteArray): LinkedHashMap<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    internal fun buildConfigJson(
        project: WebAppProject,
        availableAssetPaths: Set<String> = emptySet()
    ): String {
        val safeUrl = ProjectValidator.normalizeUrl(project.websiteUrl).ifEmpty { "https://example.com" }
        val safePushUrl = if (project.bgPushEndpointUrl.isBlank()) {
            ""
        } else {
            ProjectValidator.normalizeUrl(project.bgPushEndpointUrl)
        }
        val tabsArray = project.bottomNavEntries.take(4).joinToString(",") { "\"${escapeJson(it)}\"" }
        val groupedSitesArray = if (project.groupedSitesEnabled) {
            project.groupedSites.take(12).mapIndexed { idx, wire ->
                val site = GroupedSite.fromWire(wire, idx)
                val relAsset = "site_icons/site_$idx.png"
                val iconAsset = if (relAsset in availableAssetPaths) relAsset else ""
                "{\"label\":\"${escapeJson(site.label)}\",\"url\":\"${escapeJson(site.url)}\",\"iconAsset\":\"${escapeJson(iconAsset)}\"}"
            }.joinToString(",")
        } else {
            ""
        }
        val allowedDomainsArray = DomainRoutingHelper.collectAllowedRootHosts(project)
            .joinToString(",") { "\"${escapeJson(it)}\"" }
        return buildString {
            append('{')
            append("\"url\":\"${escapeJson(safeUrl)}\",")
            append("\"appName\":\"${escapeJson(project.appName.trim().ifEmpty { "Web App" })}\",")
            append("\"primaryColorHex\":\"${escapeJson(project.primaryColorHex)}\",")
            append("\"splashColorHex\":\"${escapeJson(project.splashColorHex)}\",")
            append("\"statusBarStyle\":\"${escapeJson(project.statusBarStyle)}\",")
            append("\"externalLinkMode\":\"${escapeJson(project.externalLinkMode)}\",")
            append("\"userAgentMode\":\"${escapeJson(project.userAgentMode)}\",")
            append("\"customUserAgent\":\"${escapeJson(project.customUserAgent)}\",")
            append("\"splashDurationMs\":${project.splashDurationMs},")
            append("\"javascriptEnabled\":${project.javascriptEnabled},")
            append("\"domStorageEnabled\":${project.domStorageEnabled},")
            append("\"zoomControlsEnabled\":${project.zoomControlsEnabled},")
            append("\"fullscreenMode\":${project.fullscreenMode},")
            append("\"splashScreenEnabled\":${project.splashScreenEnabled},")
            append("\"showTopBar\":${project.showTopBar},")
            append("\"showBottomNav\":${project.showBottomNav},")
            append("\"bottomNavEntries\":[$tabsArray],")
            append("\"groupedSitesEnabled\":${project.groupedSitesEnabled},")
            append("\"groupedSites\":[$groupedSitesArray],")
            append("\"allowedDomains\":[$allowedDomainsArray],")
            append("\"permFileUpload\":${project.permFileUpload},")
            append("\"permCamera\":${project.permCamera},")
            append("\"permLocation\":${project.permLocation},")
            append("\"permMicrophone\":${project.permMicrophone},")
            append("\"bgPushEnabled\":${project.bgPushEnabled},")
            append("\"bgPushEndpointUrl\":\"${escapeJson(safePushUrl)}\",")
            append("\"bgPushAuthHeader\":\"${escapeJson(project.bgPushAuthHeader.trim())}\",")
            append("\"bgPushIntervalMinutes\":${project.bgPushIntervalMinutes.coerceIn(15L, 720L)},")
            append("\"customCss\":\"${escapeJson(project.customCss)}\",")
            append("\"customJs\":\"${escapeJson(project.customJs)}\"")
            append('}')
        }
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(String.format("\\u%04x", ch.code)) else append(ch)
            }
        }
    }

    private class CountingByteArrayOutputStream : ByteArrayOutputStream() {
        var bytesWritten: Int = 0
            private set

        override fun write(b: Int) {
            super.write(b)
            bytesWritten += 1
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            super.write(b, off, len)
            bytesWritten += len
        }
    }
}
