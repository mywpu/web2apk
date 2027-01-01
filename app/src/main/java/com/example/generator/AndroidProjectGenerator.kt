package com.example.generator

import com.example.data.AppOrientation
import com.example.data.BottomNavItem
import com.example.data.DomainRoutingHelper
import com.example.data.ExternalLinkMode
import com.example.data.GroupedSite
import com.example.data.IconGlyph
import com.example.data.ProjectValidator
import com.example.data.StatusBarStyle
import com.example.data.UserAgentMode
import com.example.data.WebAppProject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class GeneratedFile(
    val path: String,
    val language: String,
    val content: String
)

data class PreflightCheck(
    val title: String,
    val detail: String,
    val passed: Boolean,
    val isWarningOnly: Boolean = false
)

object AndroidProjectGenerator {

    fun slugify(name: String): String {
        return name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifEmpty { "web2apk-app" }
    }

    fun artifactFileName(project: WebAppProject): String {
        val slug = slugify(project.appName)
        val ver = project.versionName.trim().ifEmpty { "1.0.0" }.replace(Regex("[^a-zA-Z0-9._-]"), "")
        return "${slug}-v${ver}-android.zip"
    }

    fun runPreflightChecks(project: WebAppProject): List<PreflightCheck> {
        val normalizedUrl = ProjectValidator.normalizeUrl(project.websiteUrl)
        val isHttps = normalizedUrl.startsWith("https://", ignoreCase = true)
        val isValidUrl = normalizedUrl.length >= 10 &&
            (isHttps || normalizedUrl.startsWith("http://", ignoreCase = true))
        val isValidPkg = ProjectValidator.PACKAGE_NAME_REGEX.matches(project.packageName.trim())
        val isValidName = project.appName.trim().length in 1..30
        val isHexValid = ProjectValidator.HEX_COLOR_REGEX.matches(project.primaryColorHex)

        return listOf(
            PreflightCheck(
                title = "Target Website URL",
                detail = when {
                    !isValidUrl -> "Enter a valid https:// website address."
                    !isHttps -> "Uses HTTP cleartext; HTTPS is strongly recommended for Play Store."
                    else -> "HTTPS endpoint configured (${normalizedUrl.take(42)})."
                },
                passed = isHttps,
                isWarningOnly = isValidUrl && !isHttps
            ),
            PreflightCheck(
                title = "Android Application ID",
                detail = if (isValidPkg) {
                    "Valid reverse-DNS package: ${project.packageName.trim()}"
                } else {
                    "Must be lowercase dot-separated segments (e.g. com.company.app)."
                },
                passed = isValidPkg
            ),
            PreflightCheck(
                title = "Play Store App Title",
                detail = if (isValidName) {
                    "\"${project.appName.trim()}\" (${project.appName.trim().length}/30 chars)"
                } else {
                    "App name must be 1 to 30 characters."
                },
                passed = isValidName
            ),
            PreflightCheck(
                title = "WebView Runtime Config",
                detail = buildString {
                    append(if (project.javascriptEnabled) "JS On" else "JS Off")
                    append(" • ")
                    append(if (project.domStorageEnabled) "DOM Storage On" else "DOM Storage Off")
                    append(" • ")
                    append(ExternalLinkMode.fromWire(project.externalLinkMode).label)
                },
                passed = project.javascriptEnabled,
                isWarningOnly = !project.javascriptEnabled
            ),
            PreflightCheck(
                title = "Adaptive Launcher & Theme",
                detail = if (isHexValid) {
                    "Primary ${project.primaryColorHex} • Adaptive Icon + Splash ready"
                } else {
                    "Invalid hex color format."
                },
                passed = isHexValid
            )
        )
    }

    fun generateFiles(project: WebAppProject, hasCustomIconImage: Boolean = false): List<GeneratedFile> {
        val pkg = project.packageName.trim().ifEmpty { "com.example.webapp" }
        val pkgPath = pkg.replace('.', '/')
        val rootName = project.appName.trim().replace("\"", "").ifEmpty { "WebApp" }
        val safeUrl = ProjectValidator.normalizeUrl(project.websiteUrl).ifEmpty { "https://example.com" }
        val orientation = AppOrientation.fromWire(project.orientation)
        val statusBarStyle = StatusBarStyle.fromWire(project.statusBarStyle)
        val linkMode = ExternalLinkMode.fromWire(project.externalLinkMode)
        val uaMode = UserAgentMode.fromWire(project.userAgentMode)
        val glyph = IconGlyph.fromWire(project.iconGlyph)
        val navItems = project.bottomNavEntries.take(4).map { BottomNavItem.fromWire(it) }

        return listOf(
            GeneratedFile(
                path = "settings.gradle.kts",
                language = "kotlin",
                content = buildSettingsGradle(rootName)
            ),
            GeneratedFile(
                path = "build.gradle.kts",
                language = "kotlin",
                content = buildRootGradle()
            ),
            GeneratedFile(
                path = "gradle.properties",
                language = "properties",
                content = buildGradleProperties()
            ),
            GeneratedFile(
                path = "gradle/wrapper/gradle-wrapper.properties",
                language = "properties",
                content = buildGradleWrapperProperties()
            ),
            GeneratedFile(
                path = "app/build.gradle.kts",
                language = "kotlin",
                content = buildAppGradle(project, pkg)
            ),
            GeneratedFile(
                path = "app/proguard-rules.pro",
                language = "text",
                content = buildProguardRules()
            ),
            GeneratedFile(
                path = "app/src/main/AndroidManifest.xml",
                language = "xml",
                content = buildManifest(project, safeUrl, orientation)
            ),
            GeneratedFile(
                path = "app/src/main/java/$pkgPath/MainActivity.kt",
                language = "kotlin",
                content = buildMainActivity(
                    project = project,
                    pkg = pkg,
                    safeUrl = safeUrl,
                    statusBarStyle = statusBarStyle,
                    linkMode = linkMode,
                    uaMode = uaMode,
                    navItems = navItems
                )
            ),
            GeneratedFile(
                path = "app/src/main/res/values/strings.xml",
                language = "xml",
                content = buildStringsXml(rootName)
            ),
            GeneratedFile(
                path = "app/src/main/res/values/colors.xml",
                language = "xml",
                content = buildColorsXml(project)
            ),
            GeneratedFile(
                path = "app/src/main/res/values/themes.xml",
                language = "xml",
                content = buildThemesXml(project, statusBarStyle)
            ),
            GeneratedFile(
                path = "app/src/main/res/drawable/ic_launcher_background.xml",
                language = "xml",
                content = buildIconBackgroundXml(project.iconBgHex)
            ),
            GeneratedFile(
                path = "app/src/main/res/drawable/ic_launcher_foreground.xml",
                language = "xml",
                content = buildIconForegroundXml(glyph, hasCustomIconImage)
            ),
            GeneratedFile(
                path = "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
                language = "xml",
                content = buildAdaptiveIconXml()
            ),
            GeneratedFile(
                path = "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
                language = "xml",
                content = buildAdaptiveIconXml()
            ),
            GeneratedFile(
                path = "README.md",
                language = "markdown",
                content = buildReadme(project, pkg, safeUrl)
            )
        )
    }

    fun writeProjectZip(
        project: WebAppProject,
        outputStream: OutputStream,
        customIconFile: File? = null
    ): Pair<Int, Long> {
        val hasCustomIcon = customIconFile != null && customIconFile.exists() && customIconFile.length() > 0L
        val generatedFiles = generateFiles(project, hasCustomIcon)
        val rootFolder = slugify(project.appName)

        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zos ->
            generatedFiles.forEach { file ->
                val entry = ZipEntry("$rootFolder/${file.path}")
                zos.putNextEntry(entry)
                zos.write(file.content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            if (hasCustomIcon && customIconFile != null) {
                val iconEntry = ZipEntry("$rootFolder/app/src/main/res/drawable/ic_custom_logo.png")
                zos.putNextEntry(iconEntry)
                zos.write(customIconFile.readBytes())
                zos.closeEntry()
            }
        }

        val bytes = buffer.toByteArray()
        outputStream.write(bytes)
        outputStream.flush()
        val totalFiles = generatedFiles.size + if (hasCustomIcon) 1 else 0
        return totalFiles to bytes.size.toLong()
    }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "\\'")

    private fun escapeKotlinString(input: String): String = input
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("$", "\\$")
        .replace("\n", "\\n")
        .replace("\r", "")

    private fun buildSettingsGradle(rootName: String): String = """
        pluginManagement {
            repositories {
                google()
                mavenCentral()
                gradlePluginPortal()
            }
        }
        dependencyResolutionManagement {
            repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
            repositories {
                google()
                mavenCentral()
            }
        }
        rootProject.name = "${escapeKotlinString(rootName)}"
        include(":app")
    """.trimIndent() + "\n"

    private fun buildRootGradle(): String = """
        plugins {
            id("com.android.application") version "8.7.3" apply false
            id("org.jetbrains.kotlin.android") version "2.0.21" apply false
        }
    """.trimIndent() + "\n"

    private fun buildGradleProperties(): String = """
        org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
        android.useAndroidX=true
        kotlin.code.style=official
        android.nonTransitiveRClass=true
    """.trimIndent() + "\n"

    private fun buildGradleWrapperProperties(): String = """
        distributionBase=GRADLE_USER_HOME
        distributionPath=wrapper/dists
        distributionUrl=https\://services.gradle.org/distributions/gradle-8.9-bin.zip
        zipStoreBase=GRADLE_USER_HOME
        zipStorePath=wrapper/dists
    """.trimIndent() + "\n"

    private fun buildAppGradle(project: WebAppProject, pkg: String): String = """
        plugins {
            id("com.android.application")
            id("org.jetbrains.kotlin.android")
        }

        android {
            namespace = "$pkg"
            compileSdk = 35

            defaultConfig {
                applicationId = "$pkg"
                minSdk = 24
                targetSdk = 35
                versionCode = ${project.versionCode}
                versionName = "${escapeKotlinString(project.versionName.ifEmpty { "1.0.0" })}"
            }

            buildTypes {
                release {
                    isMinifyEnabled = true
                    isShrinkResources = true
                    proguardFiles(
                        getDefaultProguardFile("proguard-android-optimize.txt"),
                        "proguard-rules.pro"
                    )
                }
            }

            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }

            kotlinOptions {
                jvmTarget = "17"
            }
        }

        dependencies {
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.appcompat:appcompat:1.7.0")
            implementation("com.google.android.material:material:1.12.0")
            implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
            implementation("androidx.browser:browser:1.8.0")
            implementation("androidx.webkit:webkit:1.12.1")
        }
    """.trimIndent() + "\n"

    private fun buildProguardRules(): String = """
        # Keep WebView JavaScript interfaces if added later
        -keepattributes *Annotation*
        -keepclassmembers class * {
            @android.webkit.JavascriptInterface <methods>;
        }
    """.trimIndent() + "\n"

    private fun buildManifest(
        project: WebAppProject,
        safeUrl: String,
        orientation: AppOrientation
    ): String {
        val usesCleartext = safeUrl.startsWith("http://", ignoreCase = true)
        val extraPerms = buildList {
            if (project.permCamera) add("""    <uses-permission android:name="android.permission.CAMERA" />""")
            if (project.permLocation) {
                add("""    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />""")
                add("""    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />""")
            }
            if (project.permMicrophone) add("""    <uses-permission android:name="android.permission.RECORD_AUDIO" />""")
            if (project.bgPushEnabled) {
                add("""    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />""")
                add("""    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />""")
                add("""    <uses-permission android:name="android.permission.WAKE_LOCK" />""")
            }
        }.joinToString("\n")
        val permsSection = if (extraPerms.isNotEmpty()) "\n$extraPerms" else ""

        return """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">

                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />$permsSection

                <application
                    android:allowBackup="true"
                    android:icon="@mipmap/ic_launcher"
                    android:label="@string/app_name"
                    android:roundIcon="@mipmap/ic_launcher_round"
                    android:supportsRtl="true"
                    android:theme="@style/Theme.WebApp"
                    android:usesCleartextTraffic="$usesCleartext">

                    <activity
                        android:name=".MainActivity"
                        android:configChanges="orientation|screenSize|keyboardHidden"
                        android:exported="true"
                        android:screenOrientation="${orientation.manifestValue}">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>

            </manifest>
        """.trimIndent() + "\n"
    }

    private fun buildMainActivity(
        project: WebAppProject,
        pkg: String,
        safeUrl: String,
        statusBarStyle: StatusBarStyle,
        linkMode: ExternalLinkMode,
        uaMode: UserAgentMode,
        navItems: List<BottomNavItem>
    ): String {
        val safeCss = escapeKotlinString(project.customCss.trim())
        val safeJs = escapeKotlinString(project.customJs.trim())
        val safeUa = escapeKotlinString(project.customUserAgent.trim())
        val lightStatusBar = statusBarStyle == StatusBarStyle.DARK_ICONS
        val navArrayCode = navItems.joinToString(",\n            ") {
            """"${escapeKotlinString(it.label)}" to "${escapeKotlinString(it.path)}""""
        }
        val allowedHostsCode = DomainRoutingHelper.collectAllowedRootHosts(project)
            .joinToString(", ") { """"${escapeKotlinString(it)}"""" }

        return """
            package $pkg

            import android.Manifest
            import android.annotation.SuppressLint
            import android.content.Intent
            import android.content.pm.PackageManager
            import android.graphics.Bitmap
            import android.graphics.Color
            import android.net.Uri
            import android.os.Build
            import android.os.Bundle
            import android.os.Handler
            import android.os.Looper
            import android.view.Gravity
            import android.view.View
            import android.view.ViewGroup
            import android.view.WindowManager
            import android.webkit.GeolocationPermissions
            import android.webkit.JavascriptInterface
            import android.webkit.PermissionRequest
            import android.webkit.ValueCallback
            import android.webkit.WebChromeClient
            import android.webkit.WebResourceError
            import android.webkit.WebResourceRequest
            import android.webkit.WebSettings
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import android.widget.FrameLayout
            import android.widget.LinearLayout
            import android.widget.TextView
            import androidx.activity.OnBackPressedCallback
            import androidx.activity.result.contract.ActivityResultContracts
            import androidx.appcompat.app.AppCompatActivity
            import androidx.browser.customtabs.CustomTabsIntent
            import androidx.core.content.ContextCompat
            import androidx.core.view.WindowCompat
            import androidx.core.view.WindowInsetsCompat
            import androidx.core.view.WindowInsetsControllerCompat
            import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
            import com.google.android.material.bottomnavigation.BottomNavigationView

            class MainActivity : AppCompatActivity() {

                private lateinit var rootContainer: FrameLayout
                private lateinit var webView: WebView
                private var swipeRefresh: SwipeRefreshLayout? = null
                private var filePathCallback: ValueCallback<Array<Uri>>? = null
                private var pendingWebPermission: PermissionRequest? = null
                private var pendingGeoOrigin: String? = null
                private var pendingGeoCallback: GeolocationPermissions.Callback? = null

                private val baseUrl = "${escapeKotlinString(safeUrl)}"
                private val baseHost: String = Uri.parse(baseUrl).host.orEmpty()
                private val allowedRootHosts: Set<String> = setOf($allowedHostsCode)
                private val customCss = "$safeCss"
                private val customJs = "$safeJs"
                private val navTabs: List<Pair<String, String>> = listOf(
                    $navArrayCode
                )

                private val fileChooserLauncher = registerForActivityResult(
                    ActivityResultContracts.OpenMultipleDocuments()
                ) { uris ->
                    filePathCallback?.onReceiveValue(uris.toTypedArray())
                    filePathCallback = null
                }

                private val runtimePermissionLauncher = registerForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    pendingWebPermission?.let { req ->
                        val allGranted = grants.values.all { it }
                        if (allGranted) req.grant(req.resources) else req.deny()
                        pendingWebPermission = null
                    }
                    pendingGeoCallback?.let { cb ->
                        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                        cb.invoke(pendingGeoOrigin, granted, false)
                        pendingGeoOrigin = null
                        pendingGeoCallback = null
                    }
                }

                private fun requestStartupPermissions() {
                    val needed = mutableListOf<String>()
                    if (${project.permCamera}) needed += Manifest.permission.CAMERA
                    if (${project.permMicrophone}) needed += Manifest.permission.RECORD_AUDIO
                    if (${project.permLocation}) {
                        needed += Manifest.permission.ACCESS_FINE_LOCATION
                        needed += Manifest.permission.ACCESS_COARSE_LOCATION
                    }
                    val missing = needed.filter {
                        ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isNotEmpty()) {
                        runtimePermissionLauncher.launch(missing.toTypedArray())
                    }
                }

                inner class PermissionJsBridge {
                    @JavascriptInterface
                    fun requestAllPermissions() = runOnUiThread { requestStartupPermissions() }

                    @JavascriptInterface
                    fun requestCamera() = runOnUiThread {
                        runtimePermissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    }

                    @JavascriptInterface
                    fun requestMicrophone() = runOnUiThread {
                        runtimePermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    }

                    @JavascriptInterface
                    fun requestLocation() = runOnUiThread {
                        runtimePermissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    }

                    @JavascriptInterface
                    fun requestNotifications() = runOnUiThread {
                        if (Build.VERSION.SDK_INT >= 33) {
                            runtimePermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                        }
                    }

                    @JavascriptInterface
                    fun hasPermission(permission: String): Boolean =
                        ContextCompat.checkSelfPermission(this@MainActivity, permission) == PackageManager.PERMISSION_GRANTED
                }

                @SuppressLint("SetJavaScriptEnabled")
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)

                    val primaryColor = Color.parseColor("${project.primaryColorHex}")
                    val splashColor = Color.parseColor("${project.splashColorHex}")

                    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                    insetsController.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (${project.fullscreenMode}) {
                        insetsController.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        insetsController.hide(WindowInsetsCompat.Type.statusBars())
                    }

                    if (Build.VERSION.SDK_INT >= 28) {
                        window.attributes = window.attributes.apply {
                            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                            } else {
                                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                            }
                        }
                    }

                    rootContainer = FrameLayout(this).apply {
                        setBackgroundColor(splashColor)
                    }
                    val mainColumn = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                    androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, insets ->
                        val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
                        mainColumn.setPadding(cutout.left, cutout.top, cutout.right, cutout.bottom)
                        insets
                    }

                    fun applyTopBarColor(color: Int) {
                        rootContainer.setBackgroundColor(color)
                        if (::webView.isInitialized) webView.setBackgroundColor(color)
                        window.statusBarColor = color
                        window.navigationBarColor = color
                        window.decorView.setBackgroundColor(color)
                        val luminance = 0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)
                        insetsController.isAppearanceLightStatusBars = luminance > 160.0
                        insetsController.isAppearanceLightNavigationBars = luminance > 160.0
                    }

                    webView = WebView(this).apply {
                        setBackgroundColor(splashColor)
                        settings.javaScriptEnabled = ${project.javascriptEnabled}
                        settings.domStorageEnabled = ${project.domStorageEnabled}
                        settings.builtInZoomControls = ${project.zoomControlsEnabled}
                        settings.displayZoomControls = false
                        settings.setSupportZoom(${project.zoomControlsEnabled})
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setGeolocationEnabled(${project.permLocation})
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        addJavascriptInterface(PermissionJsBridge(), "Web2ApkPermissions")
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun setTopColor(r: Int, g: Int, b: Int) {
                                val c = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
                                runOnUiThread { applyTopBarColor(c) }
                            }
                        }, "Web2ApkTheme")
                        ${
                            when (uaMode) {
                                UserAgentMode.DESKTOP -> """settings.userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36""""
                                UserAgentMode.CUSTOM -> if (safeUa.isNotEmpty()) """settings.userAgentString = "$safeUa"""" else "// Default mobile User-Agent"
                                UserAgentMode.MOBILE_DEFAULT -> "// Default mobile User-Agent"
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val targetUri = request?.url ?: return false
                                if (!request.isForMainFrame) return false
                                val host = targetUri.host.orEmpty().lowercase().removePrefix("www.")
                                val isInScope = host.isNotEmpty() && allowedRootHosts.any { root ->
                                    host == root || host.endsWith(".${'$'}root")
                                }
                                val isExternal = host.isNotEmpty() && allowedRootHosts.isNotEmpty() && !isInScope

                                if (!isExternal) return false

                                return when ("${linkMode.wire}") {
                                    "IN_APP" -> false
                                    "CUSTOM_TABS" -> {
                                        startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                                        true
                                    }
                                    else -> {
                                        // Open external URL in an in-app popup window with an X close button;
                                        // if the popup redirects back to appRoot, close it and load that URL in webView.
                                        openExternalPopupWindow(targetUri.toString())
                                        true
                                    }
                                }
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                super.onPageCommitVisible(view, url)
                                view?.evaluateJavascript(
                                    "(function(){if(!window.Web2ApkTheme)return;var el=document.elementFromPoint((window.innerWidth||360)/2,4)||document.body||document.documentElement;var cur=el;while(cur&&cur.nodeType===1){var m=getComputedStyle(cur).backgroundColor.match(/rgba?\\(\\s*(\\d+)[,\\s]+(\\d+)[,\\s]+(\\d+)(?:[,/\\s]+([\\d.]+))?\\)/);if(m&&(m[4]===undefined||parseFloat(m[4])>=0.1)){window.Web2ApkTheme.setTopColor(+m[1],+m[2],+m[3]);return;}cur=cur.parentElement;}})();",
                                    null
                                )
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                swipeRefresh?.isRefreshing = false
                                view?.evaluateJavascript(
                                    "(function(){if(!window.Web2ApkTheme)return;var el=document.elementFromPoint((window.innerWidth||360)/2,4)||document.body||document.documentElement;var cur=el;while(cur&&cur.nodeType===1){var m=getComputedStyle(cur).backgroundColor.match(/rgba?\\(\\s*(\\d+)[,\\s]+(\\d+)[,\\s]+(\\d+)(?:[,/\\s]+([\\d.]+))?\\)/);if(m&&(m[4]===undefined||parseFloat(m[4])>=0.1)){window.Web2ApkTheme.setTopColor(+m[1],+m[2],+m[3]);return;}cur=cur.parentElement;}})();",
                                    null
                                )
                                if (customCss.isNotBlank()) {
                                    val encodedCss = customCss.replace("'", "\\'")
                                    view?.evaluateJavascript(
                                        "(function(){var s=document.createElement('style');s.innerHTML='${'$'}encodedCss';document.head.appendChild(s);})();",
                                        null
                                    )
                                }
                                if (customJs.isNotBlank()) {
                                    view?.evaluateJavascript(customJs, null)
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    swipeRefresh?.isRefreshing = false
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                if (!${project.permFileUpload}) return false
                                this@MainActivity.filePathCallback?.onReceiveValue(null)
                                this@MainActivity.filePathCallback = filePathCallback
                                fileChooserLauncher.launch(arrayOf("*/*"))
                                return true
                            }

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                val req = request ?: return
                                val androidPerms = mutableListOf<String>()
                                for (res in req.resources) {
                                    if (res == PermissionRequest.RESOURCE_VIDEO_CAPTURE && ${project.permCamera}) {
                                        androidPerms += Manifest.permission.CAMERA
                                    }
                                    if (res == PermissionRequest.RESOURCE_AUDIO_CAPTURE && ${project.permMicrophone}) {
                                        androidPerms += Manifest.permission.RECORD_AUDIO
                                    }
                                }
                                if (androidPerms.isEmpty()) {
                                    req.deny()
                                    return
                                }
                                val missing = androidPerms.filter {
                                    ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED
                                }
                                if (missing.isEmpty()) {
                                    req.grant(req.resources)
                                } else {
                                    pendingWebPermission?.deny()
                                    pendingWebPermission = req
                                    runtimePermissionLauncher.launch(missing.toTypedArray())
                                }
                            }

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String?,
                                callback: GeolocationPermissions.Callback?
                            ) {
                                if (!${project.permLocation} || callback == null) {
                                    callback?.invoke(origin, false, false)
                                    return
                                }
                                val fineGranted = ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ) == PackageManager.PERMISSION_GRANTED
                                if (fineGranted) {
                                    callback.invoke(origin, true, false)
                                } else {
                                    pendingGeoOrigin = origin
                                    pendingGeoCallback = callback
                                    runtimePermissionLauncher.launch(
                                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                    )
                                }
                            }
                        }
                    }

                    val contentWeightParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )

                    if (${project.pullToRefreshEnabled}) {
                        val refreshLayout = SwipeRefreshLayout(this).apply {
                            layoutParams = contentWeightParams
                            setColorSchemeColors(primaryColor)
                            addView(webView)
                            setOnRefreshListener { webView.reload() }
                        }
                        swipeRefresh = refreshLayout
                        mainColumn.addView(refreshLayout)
                    } else {
                        webView.layoutParams = contentWeightParams
                        mainColumn.addView(webView)
                    }

                    if (${project.showBottomNav} && navTabs.isNotEmpty()) {
                        val bottomNav = BottomNavigationView(this).apply {
                            navTabs.forEachIndexed { index, (label, _) ->
                                menu.add(0, index, index, label)
                                    .setIcon(android.R.drawable.ic_menu_compass)
                            }
                            setOnItemSelectedListener { item ->
                                val path = navTabs.getOrNull(item.itemId)?.second ?: "/"
                                val target = if (path.startsWith("http")) path else baseUrl.trimEnd('/') + "/" + path.trimStart('/')
                                webView.loadUrl(target)
                                true
                            }
                        }
                        mainColumn.addView(bottomNav)
                    }

                    rootContainer.addView(mainColumn)

                    if (${project.splashScreenEnabled}) {
                        val splashOverlay = FrameLayout(this).apply {
                            setBackgroundColor(splashColor)
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val titleView = TextView(context).apply {
                                text = getString(R.string.app_name)
                                textSize = 24f
                                val splashLum = 0.299 * Color.red(splashColor) + 0.587 * Color.green(splashColor) + 0.114 * Color.blue(splashColor)
                                setTextColor(if (splashLum > 160.0) Color.parseColor("#141413") else Color.WHITE)
                                gravity = Gravity.CENTER
                                textAlignment = View.TEXT_ALIGNMENT_CENTER
                                isSingleLine = false
                                maxLines = 4
                                ellipsize = null
                                setPadding(64, 16, 64, 16)
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    Gravity.CENTER
                                )
                            }
                            addView(titleView)
                        }
                        rootContainer.addView(splashOverlay)
                        Handler(Looper.getMainLooper()).postDelayed({
                            splashOverlay.animate().alpha(0f).setDuration(260L).withEndAction {
                                rootContainer.removeView(splashOverlay)
                            }.start()
                        }, ${project.splashDurationMs}L)
                    }

                    setContentView(rootContainer)
                    webView.loadUrl(baseUrl)
                    requestStartupPermissions()

                    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                        override fun handleOnBackPressed() {
                            if (webView.canGoBack()) {
                                webView.goBack()
                            } else {
                                isEnabled = false
                                onBackPressedDispatcher.onBackPressed()
                            }
                        }
                    })
                }
            }
        """.trimIndent() + "\n"
    }

    private fun buildStringsXml(appName: String): String = """
        <resources>
            <string name="app_name">${escapeXml(appName)}</string>
        </resources>
    """.trimIndent() + "\n"

    private fun buildColorsXml(project: WebAppProject): String = """
        <resources>
            <color name="brand_primary">${project.primaryColorHex}</color>
            <color name="splash_background">${project.splashColorHex}</color>
            <color name="icon_background">${project.iconBgHex}</color>
        </resources>
    """.trimIndent() + "\n"

    private fun buildThemesXml(project: WebAppProject, statusBarStyle: StatusBarStyle): String {
        val lightBar = statusBarStyle == StatusBarStyle.DARK_ICONS
        return """
            <resources>
                <style name="Theme.WebApp" parent="Theme.Material3.DayNight.NoActionBar">
                    <item name="colorPrimary">@color/brand_primary</item>
                    <item name="android:statusBarColor">@color/brand_primary</item>
                    <item name="android:windowLightStatusBar">$lightBar</item>
                </style>
            </resources>
        """.trimIndent() + "\n"
    }

    private fun buildIconBackgroundXml(bgHex: String): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <shape xmlns:android="http://schemas.android.com/apk/res/android"
            android:shape="rectangle">
            <solid android:color="$bgHex" />
        </shape>
    """.trimIndent() + "\n"

    private fun buildIconForegroundXml(glyph: IconGlyph, hasCustomIcon: Boolean): String {
        if (hasCustomIcon) {
            return """
                <?xml version="1.0" encoding="utf-8"?>
                <layer-list xmlns:android="http://schemas.android.com/apk/res/android">
                    <item
                        android:width="66dp"
                        android:height="66dp"
                        android:drawable="@drawable/ic_custom_logo"
                        android:gravity="center" />
                </layer-list>
            """.trimIndent() + "\n"
        }

        val vectorPath = when (glyph) {
            IconGlyph.GLOBE -> "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM11,19.93C7.05,19.44 4,16.08 4,12c0,-0.62 0.08,-1.21 0.21,-1.79L9,15v1c0,1.1 0.9,2 2,2v1.93zM17.9,17.39c-0.26,-0.81 -1,-1.39 -1.9,-1.39h-1v-3c0,-0.55 -0.45,-1 -1,-1H8v-2h2c0.55,0 1,-0.45 1,-1V7h2c1.1,0 2,-0.9 2,-2v-0.41c2.93,1.19 5,4.06 5,7.41 0,2.08 -0.8,3.97 -2.1,5.39z"
            IconGlyph.ROCKET -> "M12,2C8.13,5.2 6,9.5 6,14l-2,2v2h5l1,2h4l1,-2h5v-2l-2,-2c0,-4.5 -2.13,-8.8 -6,-12zM12,11.5c-1.1,0 -2,-0.9 -2,-2s0.9,-2 2,-2 2,0.9 2,2 -0.9,2 -2,2z"
            IconGlyph.STORE -> "M18.36,9l0.6,3H5.04l0.6,-3h12.72M20,4H4v2h16V4zM20,7H4l-1,5v2h1v6h10v-6h4v6h2v-6h1v-2l-1,-5zM6,18v-4h6v4H6z"
            IconGlyph.BOLT -> "M11,21h-1l1,-7H7.5c-0.58,0 -0.57,-0.32 -0.38,-0.66 0.19,-0.34 0.05,-0.08 0.07,-0.12C8.48,10.94 10.42,7.54 13,3h1l-1,7h3.5c0.49,0 0.56,0.33 0.47,0.51l-0.07,0.15C12.96,17.55 11,21 11,21z"
            IconGlyph.CODE -> "M9.4,16.6L4.8,12l4.6,-4.6L8,6l-6,6 6,6 1.4,-1.4zM14.6,16.6l4.6,-4.6 -4.6,-4.6L16,6l6,6 -6,6 -1.4,-1.4z"
            IconGlyph.SPARK -> "M12,2L14.8,9.2L22,12L14.8,14.8L12,22L9.2,14.8L2,12L9.2,9.2L12,2Z"
            IconGlyph.LAYERS -> "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z"
            IconGlyph.MONOGRAM -> "M12,2A10,10 0 1,0 22,12A10,10 0 0,0 12,2ZM12,6A3,3 0 1,1 9,9A3,3 0 0,1 12,6ZM12,19.2C9.5,19.2 7.29,17.92 6,15.98C6.03,13.99 10,12.9 12,12.9C13.99,12.9 17.97,13.99 18,15.98C16.71,17.92 14.5,19.2 12,19.2Z"
        }

        return """
            <?xml version="1.0" encoding="utf-8"?>
            <vector xmlns:android="http://schemas.android.com/apk/res/android"
                android:width="108dp"
                android:height="108dp"
                android:viewportWidth="24"
                android:viewportHeight="24">
                <group
                    android:pivotX="12"
                    android:pivotY="12"
                    android:scaleX="0.52"
                    android:scaleY="0.52">
                    <path
                        android:fillColor="#FFFFFF"
                        android:pathData="$vectorPath" />
                </group>
            </vector>
        """.trimIndent() + "\n"
    }

    private fun buildAdaptiveIconXml(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
            <background android:drawable="@drawable/ic_launcher_background" />
            <foreground android:drawable="@drawable/ic_launcher_foreground" />
        </adaptive-icon>
    """.trimIndent() + "\n"

    private fun buildReadme(project: WebAppProject, pkg: String, safeUrl: String): String = """
        # ${project.appName} — Android WebView Project

        Generated with **Web2APK**.

        - **Package ID:** `$pkg`
        - **Target URL:** `$safeUrl`
        - **Version:** `${project.versionName}` (`versionCode = ${project.versionCode}`)
        - **Min SDK / Target SDK:** `24 / 35`
        - **Grouped Sites:** `${if (project.groupedSitesEnabled) "${project.groupedSites.size} bundled sites" else "Single-site mode"}`
        - **Allowed In-App Domains:** `${DomainRoutingHelper.collectAllowedRootHosts(project).joinToString(", ")}`
        - **Background Web Messages:** `${if (project.bgPushEnabled) "Enabled (${project.bgPushIntervalMinutes} min poll via persistent JobScheduler + Boot Receiver)" else "Disabled"}`

        ## Build Your APK / AAB in 2 Steps

        1. Extract this ZIP archive and open the folder in **Android Studio** (or run from CLI).
        2. Run the Gradle build task:

        ```bash
        # Debug APK (app/build/outputs/apk/debug/app-debug.apk)
        ./gradlew assembleDebug

        # Release App Bundle for Google Play (app/build/outputs/bundle/release/app-release.aab)
        ./gradlew bundleRelease
        ```
    """.trimIndent() + "\n"
}
