package com.example

import com.example.data.AppOrientation
import com.example.data.WebAppProject
import com.example.generator.AabBuilder
import com.example.generator.ApkSigner
import com.example.generator.WebMessageSender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class AabBuilderTest {

    @Test
    fun generatedAabPassesJarsignerAndAapt2ProtoValidation() {
        val protoFile = File("src/main/assets/web2apk_template_proto.zip")
        val apkTemplateFile = File("src/main/assets/web2apk_template.apk")
        assertTrue("Proto template must exist", protoFile.exists())
        assertTrue("APK template must exist", apkTemplateFile.exists())

        val iconPng = File("src/main/res/drawable/ic_web2apk_launcher.png").readBytes()
        val keyDir = File("/tmp/web2apk_test_keys").apply { mkdirs() }
        val identity = ApkSigner.loadOrCreateIdentity(keyDir)

        val project = WebAppProject(
            id = "aab_test_proj",
            appName = "Play Bundle App",
            packageName = "com.custom.playbundleapp",
            websiteUrl = "https://example.org/app",
            versionName = "3.2.0",
            versionCode = 42L,
            orientation = AppOrientation.LANDSCAPE.wire,
            bgPushEnabled = true,
            bgPushEndpointUrl = "https://example.org/api/push.json",
            bgPushIntervalMinutes = 15L,
            groupedSitesEnabled = true,
            groupedSites = listOf(
                "Main|https://example.org/app|site_main",
                "Docs|https://docs.example.net|site_docs"
            )
        )

        val (entryCount, aabBytes) = AabBuilder.buildSignedAabBytes(
            protoTemplateZipBytes = protoFile.readBytes(),
            binaryTemplateApkBytes = apkTemplateFile.readBytes(),
            project = project,
            squareIconPng = iconPng,
            roundIconPng = iconPng,
            identity = identity,
            extraAssets = mapOf("site_icons/site_0.png" to iconPng)
        )

        assertTrue("AAB should contain all bundle + signature entries", entryCount >= 11)
        val outAab = File("/tmp/web2apk_verified_test.aab")
        outAab.writeBytes(aabBytes)

        // 1. Verify required Google Play App Bundle directory layout
        val protoTestApk = File("/tmp/web2apk_proto_extracted.apk")
        ZipFile(outAab).use { zip ->
            assertNotNull("BundleConfig.pb missing", zip.getEntry("BundleConfig.pb"))
            assertNotNull("base/manifest/AndroidManifest.xml missing", zip.getEntry("base/manifest/AndroidManifest.xml"))
            assertNotNull("base/resources.pb missing", zip.getEntry("base/resources.pb"))
            assertNotNull("base/dex/classes.dex missing", zip.getEntry("base/dex/classes.dex"))
            assertNotNull("base/assets/webapp_config.json missing", zip.getEntry("base/assets/webapp_config.json"))
            assertNotNull("base/assets/site_icons/site_0.png missing", zip.getEntry("base/assets/site_icons/site_0.png"))
            assertNotNull("base/res/drawable-nodpi-v4/ic_launcher.png missing", zip.getEntry("base/res/drawable-nodpi-v4/ic_launcher.png"))
            assertNotNull("META-INF/MANIFEST.MF missing", zip.getEntry("META-INF/MANIFEST.MF"))
            assertNotNull("META-INF/WEB2APK.SF missing", zip.getEntry("META-INF/WEB2APK.SF"))
            assertNotNull("META-INF/WEB2APK.RSA missing", zip.getEntry("META-INF/WEB2APK.RSA"))

            val cfg = zip.getInputStream(zip.getEntry("base/assets/webapp_config.json")).bufferedReader().readText()
            assertTrue("bgPushEnabled missing in AAB config: $cfg", cfg.contains("\"bgPushEnabled\":true"))
            assertTrue("bgPushEndpointUrl missing in AAB config: $cfg", cfg.contains("\"bgPushEndpointUrl\":\"https://example.org/api/push.json\""))
            assertTrue("groupedSitesEnabled missing in AAB config: $cfg", cfg.contains("\"groupedSitesEnabled\":true"))
            assertTrue("allowedDomains docs.example.net missing in AAB config: $cfg", cfg.contains("\"docs.example.net\""))

            // Extract base/ entries into a flat proto-format APK so aapt2 can validate & convert our patched protobufs!
            ZipOutputStream(FileOutputStream(protoTestApk)).use { zos ->
                fun copyEntry(srcName: String, dstName: String) {
                    val e = requireNotNull(zip.getEntry(srcName)) { "Missing $srcName" }
                    zos.putNextEntry(ZipEntry(dstName))
                    zip.getInputStream(e).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
                copyEntry("base/manifest/AndroidManifest.xml", "AndroidManifest.xml")
                copyEntry("base/resources.pb", "resources.pb")
                copyEntry("base/res/drawable-nodpi-v4/ic_launcher.png", "res/drawable-nodpi-v4/ic_launcher.png")
                copyEntry("base/res/drawable-nodpi-v4/ic_launcher_round.png", "res/drawable-nodpi-v4/ic_launcher_round.png")
            }
        }

        // 2. Verify JAR signature of the .aab using official jarsigner
        val jarsignerProc = ProcessBuilder("jarsigner", "-verify", outAab.absolutePath)
            .redirectErrorStream(true)
            .start()
        val jarsignerOut = jarsignerProc.inputStream.bufferedReader().readText()
        val jarsignerCode = jarsignerProc.waitFor()
        assertTrue("jarsigner -verify failed ($jarsignerCode):\n$jarsignerOut", jarsignerCode == 0)
        assertTrue("Expected 'jar verified' output:\n$jarsignerOut", jarsignerOut.contains("jar verified"))

        // 3. Convert patched protobuf manifest & resources.pb back to binary APK via aapt2 and verify with aapt2 dump badging!
        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: "/opt/android/sdk"
        val aapt2 = File(sdkRoot, "build-tools/36.0.0/aapt2").absolutePath
        val binaryApk = File("/tmp/web2apk_proto_converted.apk")
        if (binaryApk.exists()) binaryApk.delete()

        val convertProc = ProcessBuilder(
            aapt2, "convert",
            "--output-format", "binary",
            "-o", binaryApk.absolutePath,
            protoTestApk.absolutePath
        ).redirectErrorStream(true).start()
        val convertOut = convertProc.inputStream.bufferedReader().readText()
        val convertCode = convertProc.waitFor()
        assertTrue("aapt2 convert failed ($convertCode):\n$convertOut", convertCode == 0)

        val badgingProc = ProcessBuilder(aapt2, "dump", "badging", binaryApk.absolutePath)
            .redirectErrorStream(true)
            .start()
        val badgingOut = badgingProc.inputStream.bufferedReader().readText()
        val badgingCode = badgingProc.waitFor()
        assertTrue("aapt2 dump badging on converted AAB failed ($badgingCode):\n$badgingOut", badgingCode == 0)
        assertTrue("AAB package name not patched:\n$badgingOut", badgingOut.contains("name='com.custom.playbundleapp'"))
        assertTrue("AAB versionCode not patched:\n$badgingOut", badgingOut.contains("versionCode='42'"))
        assertTrue("AAB versionName not patched:\n$badgingOut", badgingOut.contains("versionName='3.2.0'"))
        assertTrue("AAB app label not patched:\n$badgingOut", badgingOut.contains("application-label:'Play Bundle App'"))
        assertTrue("AAB RECEIVE_BOOT_COMPLETED missing:\n$badgingOut", badgingOut.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
    }

    @Test
    fun webMessageSenderParsesAllSupportedJsonFormats() {
        val single = WebMessageSender.parseMessageJson(
            """{"id":"m1","title":"Hello","body":"From server","url":"https://example.com/news"}"""
        )
        assertEquals(1, single.size)
        assertEquals("m1", single[0].id)
        assertEquals("Hello", single[0].title)
        assertEquals("From server", single[0].body)
        assertEquals("https://example.com/news", single[0].url)

        val wrapped = WebMessageSender.parseMessageJson(
            """{"messages":[{"id":"a","title":"T1","body":"B1"},{"id":"b","title":"T2","message":"B2","link":"https://x.io"}]}"""
        )
        assertEquals(2, wrapped.size)
        assertEquals("T2", wrapped[1].title)
        assertEquals("B2", wrapped[1].body)
        assertEquals("https://x.io", wrapped[1].url)

        val array = WebMessageSender.parseMessageJson(
            """[{"title":"Alert","text":"Direct array item"}]"""
        )
        assertEquals(1, array.size)
        assertEquals("Alert", array[0].title)
        assertEquals("Direct array item", array[0].body)
    }
}
