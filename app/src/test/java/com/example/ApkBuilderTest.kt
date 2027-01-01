package com.example

import com.example.data.AppOrientation
import com.example.data.WebAppProject
import com.example.generator.ApkBuilder
import com.example.generator.ApkSigner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ApkBuilderTest {

    @Test
    fun generatedApkPassesAapt2AndApksignerVerification() {
        val templateFile = File("src/main/assets/web2apk_template.apk")
        assertTrue("Template APK must exist at ${templateFile.absolutePath}", templateFile.exists())

        val iconPng = File("src/main/res/drawable/ic_web2apk_launcher.png").readBytes()
        val keyDir = File("/tmp/web2apk_test_keys").apply { mkdirs() }
        val identity = ApkSigner.loadOrCreateIdentity(keyDir)

        val project = WebAppProject(
            id = "test_proj",
            appName = "我的網站 App",
            packageName = "com.custom.mytravelweb",
            websiteUrl = "https://developer.android.com",
            versionName = "2.4.1",
            versionCode = 18L,
            orientation = AppOrientation.SENSOR.wire,
            primaryColorHex = "#0266A8",
            splashColorHex = "#013B74",
            permCamera = true,
            permLocation = true,
            permMicrophone = true,
            permFileUpload = true,
            bgPushEnabled = true,
            bgPushEndpointUrl = "https://example.com/api/messages.json",
            bgPushAuthHeader = "Bearer test-token",
            bgPushIntervalMinutes = 30L,
            groupedSitesEnabled = true,
            groupedSites = listOf(
                "Android Docs|https://developer.android.com|site_android",
                "Kotlin Docs|https://kotlinlang.org/docs|site_kotlin"
            ),
            allowedDomains = "material.io, *.github.com"
        )

        val (entryCount, apkBytes) = ApkBuilder.buildSignedApkBytes(
            templateApkBytes = templateFile.readBytes(),
            project = project,
            squareIconPng = iconPng,
            roundIconPng = iconPng,
            identity = identity,
            extraAssets = mapOf(
                "site_icons/site_0.png" to iconPng,
                "site_icons/site_1.png" to iconPng
            )
        )

        assertTrue("APK should contain expected entries", entryCount >= 10)
        val outApk = File("/tmp/web2apk_verified_test.apk")
        outApk.writeBytes(apkBytes)

        val sdkRoot = System.getenv("ANDROID_SDK_ROOT") ?: "/opt/android/sdk"
        val buildTools = File(sdkRoot, "build-tools/36.0.0")

        // 1. Verify with official Android apksigner (checks BOTH JAR v1 and APK Signature Scheme v2!)
        val verifyProc = ProcessBuilder(
            File(buildTools, "apksigner").absolutePath,
            "verify",
            "--verbose",
            "--print-certs",
            outApk.absolutePath
        ).redirectErrorStream(true).start()
        val verifyOut = verifyProc.inputStream.bufferedReader().readText()
        val verifyCode = verifyProc.waitFor()
        assertTrue("apksigner verify failed ($verifyCode):\n$verifyOut", verifyCode == 0)
        assertTrue("Expected v2 signature verification:\n$verifyOut", verifyOut.contains("Verified using v2 scheme (APK Signature Scheme v2): true"))

        // 2. Verify with official aapt2 dump badging (checks patched AXML manifest, package, label, version, permissions!)
        val badgingProc = ProcessBuilder(
            File(buildTools, "aapt2").absolutePath,
            "dump",
            "badging",
            outApk.absolutePath
        ).redirectErrorStream(true).start()
        val badgingOut = badgingProc.inputStream.bufferedReader().readText()
        val badgingCode = badgingProc.waitFor()
        assertTrue("aapt2 dump badging failed ($badgingCode):\n$badgingOut", badgingCode == 0)
        assertTrue("Package name not patched:\n$badgingOut", badgingOut.contains("name='com.custom.mytravelweb'"))
        assertTrue("Version code not patched:\n$badgingOut", badgingOut.contains("versionCode='18'"))
        assertTrue("Version name not patched:\n$badgingOut", badgingOut.contains("versionName='2.4.1'"))
        assertTrue("App label not patched:\n$badgingOut", badgingOut.contains("application-label:'我的網站 App'"))
        assertTrue("CAMERA permission missing:\n$badgingOut", badgingOut.contains("android.permission.CAMERA"))
        assertTrue("RECORD_AUDIO permission missing:\n$badgingOut", badgingOut.contains("android.permission.RECORD_AUDIO"))
        assertTrue("ACCESS_FINE_LOCATION permission missing:\n$badgingOut", badgingOut.contains("android.permission.ACCESS_FINE_LOCATION"))
        assertTrue("ACCESS_COARSE_LOCATION permission missing:\n$badgingOut", badgingOut.contains("android.permission.ACCESS_COARSE_LOCATION"))
        assertTrue("POST_NOTIFICATIONS permission missing:\n$badgingOut", badgingOut.contains("android.permission.POST_NOTIFICATIONS"))
        assertTrue("RECEIVE_BOOT_COMPLETED permission missing:\n$badgingOut", badgingOut.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
        assertTrue("WAKE_LOCK permission missing:\n$badgingOut", badgingOut.contains("android.permission.WAKE_LOCK"))

        // 2b. Verify 4-byte alignment of all STORED entries (resources.arsc, classes.dex, icons) with official zipalign
        val alignProc = ProcessBuilder(
            File(buildTools, "zipalign").absolutePath,
            "-c",
            "-v",
            "4",
            outApk.absolutePath
        ).redirectErrorStream(true).start()
        val alignOut = alignProc.inputStream.bufferedReader().readText()
        val alignCode = alignProc.waitFor()
        assertTrue("zipalign verification failed ($alignCode):\n$alignOut", alignCode == 0)

        // 3. Verify webapp_config.json, uncompressed classes.dex, and embedded site_icons inside the built APK
        ZipFile(outApk).use { zip ->
            val dexEntry = zip.getEntry("classes.dex")
            assertTrue("classes.dex must exist and be STORED uncompressed", dexEntry != null && dexEntry.method == java.util.zip.ZipEntry.STORED)
            val configEntry = zip.getEntry("assets/webapp_config.json")
            assertTrue("assets/webapp_config.json must exist in APK", configEntry != null)
            assertTrue("assets/site_icons/site_0.png must exist in APK", zip.getEntry("assets/site_icons/site_0.png") != null)
            assertTrue("assets/site_icons/site_1.png must exist in APK", zip.getEntry("assets/site_icons/site_1.png") != null)
            val configJson = zip.getInputStream(configEntry).bufferedReader().readText()
            assertTrue("permCamera flag missing: $configJson", configJson.contains("\"permCamera\":true"))
            assertTrue("permLocation flag missing: $configJson", configJson.contains("\"permLocation\":true"))
            assertTrue("permMicrophone flag missing: $configJson", configJson.contains("\"permMicrophone\":true"))
            assertTrue("permFileUpload flag missing: $configJson", configJson.contains("\"permFileUpload\":true"))
            assertTrue("bgPushEnabled flag missing: $configJson", configJson.contains("\"bgPushEnabled\":true"))
            assertTrue("bgPushEndpointUrl missing: $configJson", configJson.contains("\"bgPushEndpointUrl\":\"https://example.com/api/messages.json\""))
            assertTrue("bgPushIntervalMinutes missing: $configJson", configJson.contains("\"bgPushIntervalMinutes\":30"))
            assertTrue("groupedSitesEnabled missing: $configJson", configJson.contains("\"groupedSitesEnabled\":true"))
            assertTrue("groupedSites entry missing: $configJson", configJson.contains("\"iconAsset\":\"site_icons/site_1.png\""))
            assertTrue("allowedDomains kotlinlang.org missing: $configJson", configJson.contains("\"kotlinlang.org\""))
            assertTrue("allowedDomains material.io missing: $configJson", configJson.contains("\"material.io\""))
            assertTrue("allowedDomains github.com missing: $configJson", configJson.contains("\"github.com\""))
        }
    }

    @Test
    fun domainRoutingHelperMatchesCategoryDomainsAndRejectsExternal() {
        val project = WebAppProject(
            websiteUrl = "https://www.news-a.com/top",
            groupedSitesEnabled = true,
            groupedSites = listOf(
                "News A|https://news-a.com",
                "News B|https://portal.news-b.org/feed"
            ),
            allowedDomains = "cdn.shared-media.net, *.auth-sso.io"
        )
        val allowed = com.example.data.DomainRoutingHelper.collectAllowedRootHosts(project)
        assertTrue(com.example.data.DomainRoutingHelper.isInScopeHost("https://m.news-a.com/article", allowed))
        assertTrue(com.example.data.DomainRoutingHelper.isInScopeHost("https://portal.news-b.org/story", allowed))
        assertTrue(com.example.data.DomainRoutingHelper.isInScopeHost("https://login.auth-sso.io/oauth", allowed))
        assertTrue(!com.example.data.DomainRoutingHelper.isInScopeHost("https://external-ads.example.com", allowed))
    }
}
