package com.example.data

import androidx.annotation.Keep

enum class ProjectStatus(val wire: String, val label: String) {
    DRAFT("DRAFT", "Draft"),
    READY("READY", "Ready");

    companion object {
        fun fromWire(raw: String): ProjectStatus =
            entries.firstOrNull { it.wire == raw } ?: DRAFT
    }
}

enum class AppOrientation(val wire: String, val label: String, val manifestValue: String) {
    PORTRAIT("PORTRAIT", "Portrait", "portrait"),
    LANDSCAPE("LANDSCAPE", "Landscape", "landscape"),
    SENSOR("SENSOR", "Auto Rotate", "fullSensor");

    companion object {
        fun fromWire(raw: String): AppOrientation =
            entries.firstOrNull { it.wire == raw } ?: PORTRAIT
    }
}

enum class StatusBarStyle(val wire: String, val label: String) {
    LIGHT_ICONS("LIGHT_ICONS", "Light Icons"),
    DARK_ICONS("DARK_ICONS", "Dark Icons");

    companion object {
        fun fromWire(raw: String): StatusBarStyle =
            entries.firstOrNull { it.wire == raw } ?: LIGHT_ICONS
    }
}

enum class ExternalLinkMode(val wire: String, val label: String, val description: String) {
    EXTERNAL_BROWSER(
        "EXTERNAL_BROWSER",
        "In-App Popup",
        "Open other URLs in a popup window with X close button; if redirected back to your app URL, loads it in the main page"
    ),
    IN_APP(
        "IN_APP",
        "Same Page",
        "Load every link directly inside the main page without a popup"
    ),
    CUSTOM_TABS(
        "CUSTOM_TABS",
        "System Browser",
        "Leave the app and open external URLs in Android's default browser"
    );

    companion object {
        fun fromWire(raw: String): ExternalLinkMode =
            entries.firstOrNull { it.wire == raw } ?: EXTERNAL_BROWSER
    }
}

enum class UserAgentMode(val wire: String, val label: String) {
    MOBILE_DEFAULT("MOBILE_DEFAULT", "Mobile Chrome"),
    DESKTOP("DESKTOP", "Desktop Chrome"),
    CUSTOM("CUSTOM", "Custom UA");

    companion object {
        fun fromWire(raw: String): UserAgentMode =
            entries.firstOrNull { it.wire == raw } ?: MOBILE_DEFAULT
    }
}

enum class IconGlyph(val wire: String, val label: String) {
    GLOBE("GLOBE", "Globe"),
    ROCKET("ROCKET", "Rocket"),
    STORE("STORE", "Store"),
    BOLT("BOLT", "Bolt"),
    CODE("CODE", "Code"),
    SPARK("SPARK", "Spark"),
    LAYERS("LAYERS", "Layers"),
    MONOGRAM("MONOGRAM", "Initials");

    companion object {
        fun fromWire(raw: String): IconGlyph =
            entries.firstOrNull { it.wire == raw } ?: ROCKET
    }
}

enum class ExportTarget(val wire: String, val label: String) {
    SAVED_ZIP("SAVED_ZIP", "Saved APK"),
    SHARED_ZIP("SHARED_ZIP", "Shared APK"),
    SAVED_AAB("SAVED_AAB", "Saved AAB"),
    SHARED_AAB("SHARED_AAB", "Shared AAB");

    companion object {
        fun fromWire(raw: String): ExportTarget =
            entries.firstOrNull { it.wire == raw } ?: SAVED_ZIP
    }
}

data class BottomNavItem(
    val label: String,
    val path: String
) {
    fun toWire(): String = "${label.replace("|", "").trim()}|${path.replace("|", "").trim()}"

    companion object {
        fun fromWire(raw: String): BottomNavItem {
            val idx = raw.indexOf('|')
            if (idx == -1) return BottomNavItem(raw.trim().ifEmpty { "Home" }, "/")
            val lbl = raw.substring(0, idx).trim().ifEmpty { "Tab" }
            val pth = raw.substring(idx + 1).trim().ifEmpty { "/" }
            return BottomNavItem(lbl, pth)
        }
    }
}

data class GroupedSite(
    val label: String,
    val url: String,
    val iconKey: String = ""
) {
    fun effectiveIconKey(fallbackIndex: Int = 0): String {
        val cleaned = iconKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (cleaned.isNotEmpty()) return cleaned
        val host = DomainRoutingHelper.normalizeHost(url).replace(Regex("[^a-z0-9]"), "_")
        return if (host.isNotEmpty()) "site_${host.take(36)}" else "site_$fallbackIndex"
    }

    fun toWire(): String {
        val safeLabel = label.replace("|", "").trim()
        val safeUrl = ProjectValidator.normalizeUrl(url.replace("|", "").trim())
        val safeKey = effectiveIconKey()
        return "$safeLabel|$safeUrl|$safeKey"
    }

    companion object {
        fun inferLabelFromUrl(rawUrl: String): String {
            val host = DomainRoutingHelper.normalizeHost(rawUrl)
            if (host.isEmpty()) return "Site"
            val primary = host.substringBefore('.').replace(Regex("[^a-zA-Z0-9]"), " ").trim()
            return primary.replaceFirstChar { it.uppercase() }.ifEmpty { host }.take(24)
        }

        fun fromWire(raw: String, fallbackIndex: Int = 0): GroupedSite {
            val parts = raw.split('|')
            return when {
                parts.size >= 3 -> {
                    val url = ProjectValidator.normalizeUrl(parts[1].trim())
                    val lbl = parts[0].trim().ifEmpty { inferLabelFromUrl(url) }
                    val key = parts[2].trim().ifEmpty { GroupedSite(lbl, url).effectiveIconKey(fallbackIndex) }
                    GroupedSite(lbl, url, key)
                }
                parts.size == 2 -> {
                    val url = ProjectValidator.normalizeUrl(parts[1].trim())
                    val lbl = parts[0].trim().ifEmpty { inferLabelFromUrl(url) }
                    GroupedSite(lbl, url, GroupedSite(lbl, url).effectiveIconKey(fallbackIndex))
                }
                else -> {
                    val url = ProjectValidator.normalizeUrl(raw.trim())
                    val lbl = inferLabelFromUrl(url)
                    GroupedSite(lbl, url, GroupedSite(lbl, url).effectiveIconKey(fallbackIndex))
                }
            }
        }
    }
}

object DomainRoutingHelper {
    fun normalizeHost(raw: String): String {
        val trimmed = raw.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val withoutWildcard = trimmed.removePrefix("*.")
        val candidate = if (withoutWildcard.startsWith("http://") || withoutWildcard.startsWith("https://")) {
            runCatching { java.net.URI(withoutWildcard).host }.getOrNull().orEmpty()
        } else {
            withoutWildcard.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        }
        return candidate.trim().lowercase().removePrefix("www.").trimEnd('.')
    }

    fun parseCustomAllowedDomains(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(',', ';', '\n', ' ', '\t')
            .map { normalizeHost(it) }
            .filter { it.contains('.') && it.length >= 3 }
            .distinct()
    }

    fun collectAllowedRootHosts(project: WebAppProject): Set<String> {
        val hosts = LinkedHashSet<String>()
        normalizeHost(ProjectValidator.normalizeUrl(project.websiteUrl)).takeIf { it.isNotEmpty() }?.let { hosts.add(it) }
        if (project.groupedSitesEnabled) {
            project.groupedSites.take(12).forEachIndexed { idx, wire ->
                val site = GroupedSite.fromWire(wire, idx)
                normalizeHost(site.url).takeIf { it.isNotEmpty() }?.let { hosts.add(it) }
            }
        }
        if (project.showBottomNav) {
            project.bottomNavEntries.take(4).forEach { wire ->
                val tab = BottomNavItem.fromWire(wire)
                if (tab.path.startsWith("http://", ignoreCase = true) || tab.path.startsWith("https://", ignoreCase = true)) {
                    normalizeHost(tab.path).takeIf { it.isNotEmpty() }?.let { hosts.add(it) }
                }
            }
        }
        hosts.addAll(parseCustomAllowedDomains(project.allowedDomains))
        return hosts
    }

    fun isInScopeHost(urlOrHost: String, allowedRoots: Set<String>): Boolean {
        val host = normalizeHost(urlOrHost)
        if (host.isEmpty() || allowedRoots.isEmpty()) return false
        return allowedRoots.any { root ->
            host == root || host.endsWith(".$root")
        }
    }
}

@Keep
data class WebAppProject(
    val id: String = "",
    val userId: String = "local",
    val appName: String = "",
    val packageName: String = "com.example.webapp",
    val websiteUrl: String = "https://",
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val status: String = ProjectStatus.DRAFT.wire,
    val primaryColorHex: String = "#0266A8",
    val splashColorHex: String = "#013B74",
    val iconBgHex: String = "#0266A8",
    val iconGlyph: String = IconGlyph.GLOBE.wire,
    val orientation: String = AppOrientation.PORTRAIT.wire,
    val statusBarStyle: String = StatusBarStyle.LIGHT_ICONS.wire,
    val externalLinkMode: String = ExternalLinkMode.EXTERNAL_BROWSER.wire,
    val userAgentMode: String = UserAgentMode.MOBILE_DEFAULT.wire,
    val customUserAgent: String = "",
    val splashDurationMs: Long = 1000L,
    val javascriptEnabled: Boolean = true,
    val domStorageEnabled: Boolean = true,
    val pullToRefreshEnabled: Boolean = true,
    val zoomControlsEnabled: Boolean = false,
    val fullscreenMode: Boolean = false,
    val splashScreenEnabled: Boolean = true,
    val showTopBar: Boolean = false,
    val showBottomNav: Boolean = false,
    val bottomNavEntries: List<String> = listOf("Home|/", "Explore|/explore", "Profile|/profile"),
    val permCamera: Boolean = false,
    val permLocation: Boolean = false,
    val permMicrophone: Boolean = false,
    val permFileUpload: Boolean = true,
    val bgPushEnabled: Boolean = false,
    val bgPushEndpointUrl: String = "",
    val bgPushAuthHeader: String = "",
    val bgPushIntervalMinutes: Long = 15L,
    val groupedSitesEnabled: Boolean = false,
    val groupedSites: List<String> = emptyList(),
    val allowedDomains: String = "",
    val customCss: String = "",
    val customJs: String = "",
    val buildCount: Long = 0L,
    val createdAt: Long? = null,
    val updatedAt: Long? = null
)

@Keep
data class BuildRecord(
    val id: String = "",
    val userId: String = "local",
    val projectId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val artifactName: String = "",
    val exportTarget: String = ExportTarget.SAVED_ZIP.wire,
    val fileCount: Long = 0L,
    val archiveSizeBytes: Long = 0L,
    val status: String = "COMPLETED",
    val createdAt: Long? = null
)

data class StarterBlueprint(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultAppName: String,
    val defaultUrl: String,
    val primaryColorHex: String,
    val iconBgHex: String,
    val iconGlyph: IconGlyph,
    val showTopBar: Boolean,
    val showBottomNav: Boolean,
    val fullscreenMode: Boolean,
    val pullToRefreshEnabled: Boolean,
    val bottomNavEntries: List<String>,
    val groupedSitesEnabled: Boolean = false,
    val groupedSites: List<String> = emptyList()
)

object StarterBlueprints {
    val all = listOf(
        StarterBlueprint(
            id = "saas",
            title = "Web App",
            subtitle = "Clean full WebView, pull-to-refresh, DOM storage",
            defaultAppName = "My Web App",
            defaultUrl = "https://example.com",
            primaryColorHex = "#0266A8",
            iconBgHex = "#0266A8",
            iconGlyph = IconGlyph.GLOBE,
            showTopBar = false,
            showBottomNav = false,
            fullscreenMode = false,
            pullToRefreshEnabled = true,
            bottomNavEntries = listOf("Home|/", "Dashboard|/dashboard", "Settings|/settings")
        ),
        StarterBlueprint(
            id = "store",
            title = "Storefront",
            subtitle = "Bottom tabs + Custom Tabs checkout",
            defaultAppName = "Store App",
            defaultUrl = "https://example.com",
            primaryColorHex = "#0F766E",
            iconBgHex = "#0F766E",
            iconGlyph = IconGlyph.STORE,
            showTopBar = false,
            showBottomNav = true,
            fullscreenMode = false,
            pullToRefreshEnabled = true,
            bottomNavEntries = listOf("Home|/", "Shop|/shop", "Cart|/cart", "Account|/account")
        ),
        StarterBlueprint(
            id = "docs",
            title = "Docs Reader",
            subtitle = "Clean reader + pinch-to-zoom",
            defaultAppName = "Docs Reader",
            defaultUrl = "https://developer.android.com",
            primaryColorHex = "#2563EB",
            iconBgHex = "#2563EB",
            iconGlyph = IconGlyph.CODE,
            showTopBar = false,
            showBottomNav = false,
            fullscreenMode = false,
            pullToRefreshEnabled = true,
            bottomNavEntries = listOf("Home|/", "Docs|/docs")
        ),
        StarterBlueprint(
            id = "kiosk",
            title = "Fullscreen",
            subtitle = "Edge-to-edge kiosk WebView",
            defaultAppName = "Web Kiosk",
            defaultUrl = "https://example.com",
            primaryColorHex = "#1B1B1B",
            iconBgHex = "#1B1B1B",
            iconGlyph = IconGlyph.LAYERS,
            showTopBar = false,
            showBottomNav = false,
            fullscreenMode = true,
            pullToRefreshEnabled = false,
            bottomNavEntries = listOf("Home|/")
        ),
        StarterBlueprint(
            id = "grouped",
            title = "Site Bundle",
            subtitle = "Group multiple category sites with icon hub & multi-domain routing",
            defaultAppName = "Category Hub",
            defaultUrl = "https://developer.android.com",
            primaryColorHex = "#4F46E5",
            iconBgHex = "#4F46E5",
            iconGlyph = IconGlyph.LAYERS,
            showTopBar = false,
            showBottomNav = false,
            fullscreenMode = true,
            pullToRefreshEnabled = true,
            bottomNavEntries = listOf("Home|/"),
            groupedSitesEnabled = true,
            groupedSites = listOf(
                "Android Docs|https://developer.android.com|site_developer_android_com",
                "Kotlin Docs|https://kotlinlang.org/docs/home.html|site_kotlinlang_org",
                "Material 3|https://m3.material.io|site_m3_material_io"
            )
        )
    )
}

object ProjectValidator {
    val PACKAGE_NAME_REGEX = Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+$")
    val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6,8}$")

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun generatePackageName(appName: String, url: String = ""): String {
        val hostPart = runCatching {
            val normalized = normalizeUrl(url)
            val host = java.net.URI(normalized).host?.lowercase().orEmpty()
                .removePrefix("www.")
            val segments = host.split('.').filter { it.isNotBlank() }
            if (segments.size >= 2) {
                segments.dropLast(1).lastOrNull()
            } else {
                segments.firstOrNull()
            }
        }.getOrNull().orEmpty().replace(Regex("[^a-z0-9]"), "")

        val namePart = appName.lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .ifEmpty { "webapp" }

        val org = hostPart.ifEmpty { "studio" }.let { if (it.first().isDigit()) "app$it" else it }
        val app = namePart.let { if (it.first().isDigit()) "app$it" else it }
        return "com.$org.$app".take(80)
    }

    fun validate(project: WebAppProject): List<String> {
        val errors = mutableListOf<String>()
        val name = project.appName.trim()
        if (name.isEmpty() || name.length > 30) {
            errors.add("App name must be 1 to 30 characters.")
        }
        val pkg = project.packageName.trim()
        if (!PACKAGE_NAME_REGEX.matches(pkg) || pkg.length > 100) {
            errors.add("Package ID must use lowercase reverse-DNS (e.g. com.company.app).")
        }
        val url = normalizeUrl(project.websiteUrl)
        if (url.length < 10 || url.length > 500 || (!url.startsWith("https://") && !url.startsWith("http://"))) {
            errors.add("Website URL must be a valid http:// or https:// address.")
        }
        if (project.versionName.trim().isEmpty() || project.versionName.trim().length > 20) {
            errors.add("Version name must be 1 to 20 characters.")
        }
        if (project.versionCode !in 1L..100000L) {
            errors.add("Version code must be between 1 and 100000.")
        }
        if (!HEX_COLOR_REGEX.matches(project.primaryColorHex)) {
            errors.add("Primary color must be a valid #RRGGBB hex code.")
        }
        if (!HEX_COLOR_REGEX.matches(project.splashColorHex)) {
            errors.add("Splash color must be a valid #RRGGBB hex code.")
        }
        if (!HEX_COLOR_REGEX.matches(project.iconBgHex)) {
            errors.add("Icon color must be a valid #RRGGBB hex code.")
        }
        if (project.splashDurationMs !in 500L..5000L) {
            errors.add("Splash duration must be between 500ms and 5000ms.")
        }
        if (project.bottomNavEntries.size > 4) {
            errors.add("Bottom navigation supports up to 4 tabs.")
        }
        if (project.groupedSites.size > 12) {
            errors.add("Grouped site bundle supports up to 12 websites.")
        }
        if (project.allowedDomains.length > 1000) {
            errors.add("Allowed domains list must be 1000 characters or fewer.")
        }
        if (project.customCss.length > 4000) {
            errors.add("Custom CSS must be 4000 characters or fewer.")
        }
        if (project.customJs.length > 4000) {
            errors.add("Custom JS must be 4000 characters or fewer.")
        }
        return errors
    }
}
