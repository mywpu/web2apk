package com.example.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.AppOrientation
import com.example.data.ExternalLinkMode
import com.example.data.ProjectStatus
import com.example.ui.BuilderTab
import com.example.ui.StudioDestination

data class AppStrings(
    // Navigation
    val navProjects: String,
    val navBuilds: String,
    val navBuilder: String,
    val navInfo: String,

    // Home / Dashboard
    val greeting: String,
    val homeSubtitleEmpty: String,
    val homeSubtitleStats: (apps: Int, builds: Int) -> String,
    val searchPlaceholder: String,
    val yourApps: String,
    val starterTemplates: String,
    val newApp: String,
    val filterAll: String,
    val filterReady: String,
    val filterDraft: String,
    val filterTemplates: String,
    val haveOwnUrl: String,
    val tapStarterHint: String,
    val noMatchingApps: String,
    val tryDifferentFilter: String,
    val quickStarters: String,
    val newAndroidApp: String,
    val enterWebsiteUrlPrompt: String,
    val createApp: String,
    val cancel: String,
    val deleteAppTitle: String,
    val deleteAppMessage: (name: String, pkg: String) -> String,
    val delete: String,

    // Builder Tabs & Hero
    val tabOverview: String,
    val tabDesign: String,
    val tabWebView: String,
    val tabPreview: String,
    val tabApk: String,
    val buildExportApk: String,
    val untitledApp: String,
    val signedApkBadge: String,

    // Setup Tab
    val appIdentity: String,
    val websiteUrl: String,
    val fetchingWebsiteIcon: String,
    val websiteIconAutoApplied: String,
    val appName: String,
    val charactersCount: (count: Int) -> String,
    val packageId: String,
    val packageIdHint: String,
    val versionName: String,
    val versionCode: String,
    val manifestAndStatus: String,
    val screenOrientation: String,
    val projectStatus: String,
    val orientationPortrait: String,
    val orientationLandscape: String,
    val orientationAuto: String,
    val statusDraft: String,
    val statusReady: String,

    // Design Tab
    val launcherIcon: String,
    val fetchFromUrl: String,
    val uploadPng: String,
    val resetToVector: String,
    val iconBackground: String,
    val glyph: String,
    val themeAndSplash: String,
    val launchSplashScreen: String,
    val launchSplashSubtitle: String,
    val duration: String,

    // WebView & Permissions Tab
    val webviewRuntime: String,
    val javascriptTitle: String,
    val javascriptSubtitle: String,
    val domStorageTitle: String,
    val domStorageSubtitle: String,
    val pullToRefreshTitle: String,
    val pullToRefreshSubtitle: String,
    val pinchZoomTitle: String,
    val pinchZoomSubtitle: String,
    val linksAndUserAgent: String,
    val externalDomains: String,
    val userAgent: String,
    val modeInAppPopup: String,
    val modeInAppPopupDesc: String,
    val modeSamePage: String,
    val modeSamePageDesc: String,
    val modeSystemBrowser: String,
    val modeSystemBrowserDesc: String,
    val appRuntimePermissions: String,
    val permissionsSubtitle: String,
    val fileUploads: String,
    val fileUploadsSubtitle: String,
    val camera: String,
    val cameraSubtitle: String,
    val location: String,
    val locationSubtitle: String,
    val microphone: String,
    val microphoneSubtitle: String,
    val cssJsInjection: String,
    val customCss: String,
    val customJs: String,

    // Export APK Tab
    val signedAndroidApk: String,
    val websiteIconEmbedded: String,
    val monogramIconHint: String,
    val saveApk: String,
    val shareApk: String,
    val resolvePreflightError: String,
    val preflightChecks: String,
    val generatedManifestCode: String,
    val generatedManifestSubtitle: String,

    // Builds History Screen
    val apkBuilds: String,
    val apkBuildsSubtitle: String,
    val apkSigningInstall: String,
    val apkSigningGuide: String,
    val noBuildsTitle: String,
    val noBuildsSubtitle: String,
    val exportLogCount: (count: Int) -> String,

    // Live Preview
    val splash: String,
    val reload: String,
    val pageFailedToLoad: String,
    val retry: String,
    val externalPage: String,

    // Workspace Info, Language & Updates
    val workspaceTitle: String,
    val versionWorkspaceSubtitle: (version: String) -> String,
    val workspaceStats: (projects: Int, builds: Int) -> String,
    val workspacePrivacyNote: String,
    val languageTitle: String,
    val systemDefaultLanguage: String,
    val checkUpdate: String,
    val releases: String,
    val done: String,
    val newUpdateAvailable: String,
    val updateReadyFallback: String,
    val downloadUpdate: String,
    val later: String,

    // Google Play AAB Export
    val googlePlayAab: String,
    val aabSpecSubtitle: String,
    val saveAab: String,
    val shareAab: String,

    // Background Web Messages & Message Sender
    val bgWebMessages: String,
    val bgWebMessagesSubtitle: String,
    val bgPushToggleTitle: String,
    val bgPushToggleSubtitle: String,
    val messageEndpointUrl: String,
    val messageAuthHeader: String,
    val pollInterval: String,
    val openMessageSender: String,
    val sendWebMessageTitle: String,
    val messageTitleLabel: String,
    val messageBodyLabel: String,
    val messageUrlLabel: String,
    val sendMessageNow: String,
    val testFetchEndpoint: String,
    val copyApiExample: String,
    val bgPushKeepAliveHint: String,

    // Grouped Multi-Site Bundle & Allowed Domains
    val groupedSitesTitle: String,
    val groupedSitesSubtitle: String,
    val groupedSitesToggleTitle: String,
    val groupedSitesToggleSubtitle: String,
    val siteUrlLabel: String,
    val siteNameOptional: String,
    val addSite: String,
    val pasteMultipleUrls: String,
    val pasteMultipleUrlsHint: String,
    val fetchAllSiteIcons: String,
    val makeBundleIcon: String,
    val allowedDomainsTitle: String,
    val allowedDomainsHint: String,
    val bundledSitesCount: (count: Int) -> String
) {
    fun destinationLabel(dest: StudioDestination): String = when (dest) {
        StudioDestination.PROJECTS -> navProjects
        StudioDestination.BUILDER -> navBuilder
        StudioDestination.BUILDS -> navBuilds
    }

    fun builderTabLabel(tab: BuilderTab): String = when (tab) {
        BuilderTab.SETUP -> tabOverview
        BuilderTab.DESIGN -> tabDesign
        BuilderTab.ENGINE -> tabWebView
        BuilderTab.PREVIEW -> tabPreview
        BuilderTab.EXPORT -> tabApk
    }

    fun orientationLabel(mode: AppOrientation): String = when (mode) {
        AppOrientation.PORTRAIT -> orientationPortrait
        AppOrientation.LANDSCAPE -> orientationLandscape
        AppOrientation.SENSOR -> orientationAuto
    }

    fun statusLabel(status: ProjectStatus): String = when (status) {
        ProjectStatus.DRAFT -> statusDraft
        ProjectStatus.READY -> statusReady
    }

    fun externalLinkLabel(mode: ExternalLinkMode): String = when (mode) {
        ExternalLinkMode.EXTERNAL_BROWSER -> modeInAppPopup
        ExternalLinkMode.IN_APP -> modeSamePage
        ExternalLinkMode.CUSTOM_TABS -> modeSystemBrowser
    }

    fun externalLinkDesc(mode: ExternalLinkMode): String = when (mode) {
        ExternalLinkMode.EXTERNAL_BROWSER -> modeInAppPopupDesc
        ExternalLinkMode.IN_APP -> modeSamePageDesc
        ExternalLinkMode.CUSTOM_TABS -> modeSystemBrowserDesc
    }
}

val LocalAppStrings = staticCompositionLocalOf { stringsFor(AppLanguage.EN) }
