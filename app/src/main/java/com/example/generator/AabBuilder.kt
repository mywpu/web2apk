package com.example.generator

import android.content.Context
import com.example.data.AppOrientation
import com.example.data.WebAppProject
import com.example.ui.components.ProjectIconStorage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Builds a complete, JAR-signed Android App Bundle (.aab) directly on-device
 * following the official Google Play App Bundle specification:
 *  - BundleConfig.pb
 *  - base/manifest/AndroidManifest.xml (AAPT2 proto-format XmlNode)
 *  - base/resources.pb (AAPT2 proto-format ResourceTable)
 *  - base/dex/classes.dex
 *  - base/assets/webapp_config.json
 *  - base/res/drawable-nodpi-v4/ic_launcher.png
 *  - base/res/drawable-nodpi-v4/ic_launcher_round.png
 *  - META-INF/MANIFEST.MF, META-INF/WEB2APK.SF, META-INF/WEB2APK.RSA
 */
object AabBuilder {

    private const val TEMPLATE_BINARY_ASSET = "web2apk_template.apk"
    private const val TEMPLATE_PROTO_ASSET = "web2apk_template_proto.zip"

    fun aabFileName(project: WebAppProject): String {
        val slug = AndroidProjectGenerator.slugify(project.appName)
        val ver = project.versionName.trim().ifEmpty { "1.0.0" }.replace(Regex("[^a-zA-Z0-9._-]"), "")
        return "${slug}-v${ver}.aab"
    }

    fun buildSignedAab(
        context: Context,
        project: WebAppProject,
        outputStream: OutputStream
    ): Pair<Int, Long> {
        val binaryTemplateBytes = context.assets.open(TEMPLATE_BINARY_ASSET).use { it.readBytes() }
        val protoTemplateBytes = context.assets.open(TEMPLATE_PROTO_ASSET).use { it.readBytes() }
        val projectKey = project.id.ifBlank { "draft_current" }
        val squareIconPng = ProjectIconStorage.loadOrRenderSquareIconPng(
            context = context,
            projectKey = projectKey,
            appName = project.appName,
            iconBgHex = project.iconBgHex,
            sizePx = 512
        )
        val roundIconPng = ProjectIconStorage.createCircularIconPng(squareIconPng, 512)
        val siteIconAssets = ApkBuilder.collectSiteIconAssets(context, project, projectKey)
        val identity = ApkSigner.loadOrCreateIdentity(File(context.filesDir, "apk_signing"))

        val (entryCount, signedAabBytes) = buildSignedAabBytes(
            binaryTemplateApkBytes = binaryTemplateBytes,
            protoTemplateZipBytes = protoTemplateBytes,
            project = project,
            squareIconPng = squareIconPng,
            roundIconPng = roundIconPng,
            identity = identity,
            extraAssets = siteIconAssets
        )

        outputStream.write(signedAabBytes)
        outputStream.flush()
        return entryCount to signedAabBytes.size.toLong()
    }

    internal fun buildSignedAabBytes(
        binaryTemplateApkBytes: ByteArray,
        protoTemplateZipBytes: ByteArray,
        project: WebAppProject,
        squareIconPng: ByteArray,
        roundIconPng: ByteArray,
        identity: ApkSigner.SigningIdentity,
        extraAssets: Map<String, ByteArray> = emptyMap()
    ): Pair<Int, ByteArray> {
        val binaryEntries = readZipEntries(binaryTemplateApkBytes)
        val protoEntries = readZipEntries(protoTemplateZipBytes)

        val safePkg = project.packageName.trim().ifEmpty { "com.studio.webapp" }
        val safeName = project.appName.trim().ifEmpty { "Web App" }
        val safeVerName = project.versionName.trim().ifEmpty { "1.0.0" }
        val safeVerCode = project.versionCode.coerceIn(1L, 2_000_000_000L).toInt()
        val orientation = AppOrientation.fromWire(project.orientation)

        val protoManifest = requireNotNull(protoEntries["AndroidManifest.xml"]) {
            "Proto template missing AndroidManifest.xml"
        }
        val protoResources = requireNotNull(protoEntries["resources.pb"]) {
            "Proto template missing resources.pb"
        }
        val classesDex = requireNotNull(binaryEntries["classes.dex"]) {
            "Binary template missing classes.dex"
        }

        val patchedManifest = ProtoBundleEditor.patchProtoManifest(
            protoManifestBytes = protoManifest,
            newPackageName = safePkg,
            newAppName = safeName,
            newVersionName = safeVerName,
            newVersionCode = safeVerCode,
            orientation = orientation
        )
        val patchedResources = ProtoBundleEditor.patchProtoResources(
            protoResourcesBytes = protoResources,
            newPackageName = safePkg
        )
        val bundleConfigPb = ProtoBundleEditor.buildBundleConfigPb()
        val configJsonBytes = ApkBuilder.buildConfigJson(project, extraAssets.keys).toByteArray(Charsets.UTF_8)

        val payloadEntries = buildList {
            add("BundleConfig.pb" to bundleConfigPb)
            add("base/manifest/AndroidManifest.xml" to patchedManifest)
            add("base/resources.pb" to patchedResources)
            add("base/dex/classes.dex" to classesDex)
            add("base/assets/webapp_config.json" to configJsonBytes)
            add("base/res/drawable-nodpi-v4/ic_launcher.png" to squareIconPng)
            add("base/res/drawable-nodpi-v4/ic_launcher_round.png" to roundIconPng)
            extraAssets.forEach { (relPath, bytes) ->
                add("base/assets/${relPath.trimStart('/')}" to bytes)
            }
        }

        val sigEntries = ApkSigner.generateV1SignatureEntries(
            entries = payloadEntries,
            identity = identity,
            includeApkSignedHeader = false
        )

        // Put META-INF/ signature files first (standard JAR convention) followed by bundle payload
        val allEntries = sigEntries + payloadEntries
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in allEntries) {
                val entry = ZipEntry(name)
                entry.method = ZipEntry.DEFLATED
                zos.putNextEntry(entry)
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return allEntries.size to baos.toByteArray()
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
}
