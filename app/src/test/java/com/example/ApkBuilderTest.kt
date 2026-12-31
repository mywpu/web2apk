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
            bgPushIntervalMinutes = 30L
        )

        val (entryCount, apkBytes) = ApkBuilder.buildSignedApkBytes(
            templateApkBytes = templateFile.readBytes(),
            project = project,
            squareIconPng = iconPng,
            roundIconPng = iconPng,
            identity = identity
        )

        assertTrue("APK should contain expected entries", entryCount >= 8)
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

        // 3. Verify webapp_config.json inside the built APK carries runtime permission & background push flags
        ZipFile(outApk).use { zip ->
            val configEntry = zip.getEntry("assets/webapp_config.json")
            assertTrue("assets/webapp_config.json must exist in APK", configEntry != null)
            val configJson = zip.getInputStream(configEntry).bufferedReader().readText()
            assertTrue("permCamera flag missing: $configJson", configJson.contains("\"permCamera\":true"))
            assertTrue("permLocation flag missing: $configJson", configJson.contains("\"permLocation\":true"))
            assertTrue("permMicrophone flag missing: $configJson", configJson.contains("\"permMicrophone\":true"))
            assertTrue("permFileUpload flag missing: $configJson", configJson.contains("\"permFileUpload\":true"))
            assertTrue("bgPushEnabled flag missing: $configJson", configJson.contains("\"bgPushEnabled\":true"))
            assertTrue("bgPushEndpointUrl missing: $configJson", configJson.contains("\"bgPushEndpointUrl\":\"https://example.com/api/messages.json\""))
            assertTrue("bgPushIntervalMinutes missing: $configJson", configJson.contains("\"bgPushIntervalMinutes\":30"))
        }
    }
}
