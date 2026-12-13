package com.example

import com.example.data.AppOrientation
import com.example.data.WebAppProject
import com.example.generator.ApkBuilder
import com.example.generator.ApkSigner
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ApkBuilderTest {

    @Test
    fun generatedApkPassesAapt2AndApksignerVerification() {
        val templateFile = File("src/main/assets/web2apk_template.apk")
        assertTrue("Template APK must exist at ${templateFile.absolutePath}", templateFile.exists())

        val iconPng = File("src/main/res/drawable/ic_web2apk_ocean.png").readBytes()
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
            splashColorHex = "#013B74"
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

        // 2. Verify with official aapt2 dump badging (checks patched AXML manifest, package, label, version, icon!)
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
    }
}
