package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.data.BottomNavItem
import com.example.data.DomainRoutingHelper
import com.example.data.ExternalLinkMode
import com.example.data.GroupedSite
import com.example.data.ProjectValidator
import com.example.data.UserAgentMode
import com.example.data.WebAppProject
import com.example.ui.components.AppIconBadge
import com.example.ui.components.ProjectIconStorage
import com.example.ui.components.parseHexColor
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePreviewPane(
    project: WebAppProject,
    iconVersion: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val projectKey = project.id.ifBlank { "draft_current" }
    val groupedSites = remember(project.groupedSitesEnabled, project.groupedSites) {
        if (project.groupedSitesEnabled) {
            project.groupedSites.take(12).mapIndexed { idx, wire -> GroupedSite.fromWire(wire, idx) }
        } else {
            emptyList()
        }
    }
    val targetUrl = remember(project.websiteUrl, groupedSites) {
        groupedSites.firstOrNull()?.url?.takeIf { it.isNotBlank() }
            ?: ProjectValidator.normalizeUrl(project.websiteUrl).ifEmpty { "https://example.com" }
    }
    val allowedRoots = remember(project.websiteUrl, project.groupedSitesEnabled, project.groupedSites, project.showBottomNav, project.bottomNavEntries, project.allowedDomains) {
        DomainRoutingHelper.collectAllowedRootHosts(project)
    }
    val latestProject by rememberUpdatedState(project)
    val latestAllowedRoots by rememberUpdatedState(allowedRoots)

    val primaryColor = remember(project.primaryColorHex) { parseHexColor(project.primaryColorHex) }
    val splashColor = remember(project.splashColorHex) { parseHexColor(project.splashColorHex, Color(0xFF141413)) }
    val navTabs = remember(project.bottomNavEntries) {
        project.bottomNavEntries.take(4).map { BottomNavItem.fromWire(it) }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember(targetUrl) { mutableStateOf(targetUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loadStartMs by remember { mutableLongStateOf(0L) }
    var lastLoadDurationMs by remember { mutableLongStateOf(0L) }
    var selectedNavIdx by remember { mutableIntStateOf(0) }
    var activeSiteIdx by remember { mutableIntStateOf(0) }
    var showSiteHub by remember { mutableStateOf(false) }
    var showSplash by remember(project.splashScreenEnabled) { mutableStateOf(project.splashScreenEnabled) }
    var splashTrigger by remember { mutableIntStateOf(0) }
    var isExpandedFrame by remember { mutableStateOf(false) }

    // Popup overlay state for external URLs & window.open()
    var popupUrl by remember { mutableStateOf<String?>(null) }
    var popupTransportMsg by remember { mutableStateOf<Message?>(null) }
    var popupTitle by remember { mutableStateOf("") }
    var popupHost by remember { mutableStateOf("") }
    var popupProgress by remember { mutableIntStateOf(0) }
    var popupCanGoBack by remember { mutableStateOf(false) }
    var popupVisitedExternal by remember { mutableStateOf(false) }
    var popupWebViewRef by remember { mutableStateOf<WebView?>(null) }

    fun closePreviewPopup() {
        popupWebViewRef?.stopLoading()
        popupWebViewRef = null
        popupUrl = null
        popupTransportMsg = null
        popupTitle = ""
        popupHost = ""
        popupProgress = 0
        popupCanGoBack = false
        popupVisitedExternal = false
    }

    fun returnToMainPreviewWithUrl(url: String) {
        runCatching { CookieManager.getInstance().flush() }
        closePreviewPopup()
        webViewRef?.loadUrl(url)
    }

    LaunchedEffect(splashTrigger, project.splashScreenEnabled, project.splashDurationMs) {
        if (project.splashScreenEnabled && showSplash) {
            delay(project.splashDurationMs.coerceIn(500L, 4000L))
            showSplash = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = if (isExpandedFrame) 8.dp else 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Simulator Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        showSplash = true
                        splashTrigger += 1
                    },
                    enabled = project.splashScreenEnabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("replay_splash_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.splash, style = MaterialTheme.typography.labelMedium)
                }
                FilledTonalButton(
                    onClick = {
                        loadError = null
                        webViewRef?.reload()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("preview_reload_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(s.reload, style = MaterialTheme.typography.labelMedium)
                }
            }

            IconButton(
                onClick = { isExpandedFrame = !isExpandedFrame },
                modifier = Modifier.testTag("toggle_fullscreen_preview")
            ) {
                Icon(
                    imageVector = if (isExpandedFrame) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                    contentDescription = if (isExpandedFrame) "Collapse simulator frame" else "Expand simulator frame"
                )
            }
        }

        // Phone Bezel Container
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(if (isExpandedFrame) 12.dp else 24.dp),
            color = Color(0xFF141413),
            border = BorderStroke(if (isExpandedFrame) 1.5.dp else 3.dp, Color(0xFF2B2B27)),
            shadowElevation = 2.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Real Live Android WebView (nothing at the top — pure website view)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color.White)
                    ) {
                        AndroidView(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("live_webview_simulator"),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    applyProjectSettings(this, latestProject, supportMultiWindow = true)
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val uri = request?.url ?: return false
                                            if (!request.isForMainFrame) return false
                                            val mode = ExternalLinkMode.fromWire(latestProject.externalLinkMode)
                                            if (isExternalPreviewHost(uri, latestAllowedRoots) && mode != ExternalLinkMode.IN_APP) {
                                                popupVisitedExternal = true
                                                popupHost = uri.host.orEmpty()
                                                popupTitle = uri.host.orEmpty()
                                                popupTransportMsg = null
                                                popupUrl = uri.toString()
                                                return true
                                            }
                                            return false
                                        }

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            isLoading = true
                                            loadError = null
                                            loadStartMs = System.currentTimeMillis()
                                            if (!url.isNullOrBlank()) currentUrl = url
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isLoading = false
                                            if (loadStartMs > 0L) {
                                                lastLoadDurationMs = System.currentTimeMillis() - loadStartMs
                                            }
                                            if (!url.isNullOrBlank()) currentUrl = url
                                            injectCustomScripts(view, latestProject)
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                isLoading = false
                                                loadError = error?.description?.toString() ?: "Unable to reach website."
                                            }
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            progress = newProgress
                                        }

                                        override fun onCreateWindow(
                                            view: WebView?,
                                            isDialog: Boolean,
                                            isUserGesture: Boolean,
                                            resultMsg: Message?
                                        ): Boolean {
                                            if (resultMsg == null) return false
                                            popupVisitedExternal = false
                                            popupTitle = latestProject.appName.ifBlank { "External Page" }
                                            popupHost = ""
                                            popupUrl = null
                                            popupTransportMsg = resultMsg
                                            return true
                                        }
                                    }
                                    loadUrl(targetUrl)
                                    webViewRef = this
                                }
                            },
                            update = { view ->
                                applyProjectSettings(view, project, supportMultiWindow = true)
                                if (view.tag != targetUrl) {
                                    view.tag = targetUrl
                                    view.loadUrl(targetUrl)
                                }
                            }
                        )

                        if (loadError != null) {
                            Surface(
                                color = Color(0xFF141413).copy(alpha = 0.95f),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = s.pageFailedToLoad,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = loadError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF94A3B8)
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    FilledTonalButton(onClick = {
                                        loadError = null
                                        webViewRef?.loadUrl(targetUrl)
                                    }) {
                                        Text(s.retry)
                                    }
                                }
                            }
                        }
                    }

                    // Simulated Native Bottom Navigation Bar
                    if (project.showBottomNav && navTabs.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                navTabs.forEachIndexed { idx, tab ->
                                    val selected = selectedNavIdx == idx
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                selectedNavIdx = idx
                                                val dest = if (tab.path.startsWith("http")) {
                                                    tab.path
                                                } else {
                                                    targetUrl.trimEnd('/') + "/" + tab.path.trimStart('/')
                                                }
                                                webViewRef?.loadUrl(dest)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Explore,
                                            contentDescription = tab.label,
                                            tint = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating Multi-Site Hub Pill inside Simulator
                if (groupedSites.size > 1 && !showSplash) {
                    val activeSite = groupedSites[activeSiteIdx.coerceIn(0, groupedSites.lastIndex)]
                    val activeKey = activeSite.effectiveIconKey(activeSiteIdx.coerceIn(0, groupedSites.lastIndex))
                    val activeBitmap = remember(projectKey, activeKey, iconVersion) {
                        val f = ProjectIconStorage.siteIconFile(context, projectKey, activeKey)
                        if (f.exists() && f.length() > 0L) {
                            runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
                        } else null
                    }
                    Surface(
                        color = Color(0xE6141413),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = if (project.showBottomNav) 66.dp else 16.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { showSiteHub = true }
                            .testTag("preview_site_hub_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(primaryColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (activeBitmap != null) {
                                    Image(
                                        bitmap = activeBitmap,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Text(
                                        text = activeSite.label.take(1).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = "${activeSite.label} • ${groupedSites.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Multi-Site Hub Sheet Overlay inside Simulator
                androidx.compose.animation.AnimatedVisibility(
                    visible = showSiteHub && groupedSites.isNotEmpty(),
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 4 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 4 }),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { showSiteHub = false },
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                            shadowElevation = 12.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = false) {}
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = project.appName.ifBlank { "Site Bundle" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF141413)
                                        )
                                        Text(
                                            text = s.bundledSitesCount(groupedSites.size),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF6B7280)
                                        )
                                    }
                                    IconButton(onClick = { showSiteHub = false }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close site hub", tint = Color(0xFF141413))
                                    }
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    contentPadding = PaddingValues(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(groupedSites) { idx, site ->
                                        val selected = idx == activeSiteIdx
                                        val key = site.effectiveIconKey(idx)
                                        val bmp = remember(projectKey, key, iconVersion) {
                                            val f = ProjectIconStorage.siteIconFile(context, projectKey, key)
                                            if (f.exists() && f.length() > 0L) {
                                                runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
                                            } else null
                                        }
                                        Surface(
                                            color = if (selected) Color(0xFF141413) else Color(0xFFF5F6F8),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    activeSiteIdx = idx
                                                    showSiteHub = false
                                                    loadError = null
                                                    webViewRef?.loadUrl(site.url)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(primaryColor),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (bmp != null) {
                                                        Image(
                                                            bitmap = bmp,
                                                            contentDescription = null,
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else {
                                                        Text(
                                                            text = site.label.take(2).uppercase(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color.White,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = site.label,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (selected) Color.White else Color(0xFF141413),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = DomainRoutingHelper.normalizeHost(site.url),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (selected) Color.White.copy(alpha = 0.7f) else Color(0xFF6B7280),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // In-App External URL Popup Window Overlay (with X close + auto-redirect back to main page)
                val showPopup = popupUrl != null || popupTransportMsg != null
                androidx.compose.animation.AnimatedVisibility(
                    visible = showPopup,
                    enter = fadeIn() + slideInVertically(initialOffsetY = { it / 6 }),
                    exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 6 }),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(top = 14.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                            color = Color.White,
                            shadowElevation = 12.dp
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (popupCanGoBack) {
                                        IconButton(
                                            onClick = { popupWebViewRef?.goBack() },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "Back in popup",
                                                tint = Color(0xFF141413)
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp)
                                    ) {
                                        Text(
                                            text = popupTitle.ifBlank { popupHost.ifBlank { s.externalPage } },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF141413),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (popupHost.isNotBlank()) {
                                            Text(
                                                text = popupHost,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF6B7280),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { closePreviewPopup() },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("preview_popup_close_button")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFF2F4F7)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Close popup and return to app",
                                                tint = Color(0xFF141413),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFECECEC))
                                if (popupProgress in 1..99) {
                                    LinearProgressIndicator(
                                        progress = { popupProgress / 100f },
                                        color = primaryColor,
                                        trackColor = Color.Transparent,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(2.dp)
                                    )
                                }
                                AndroidView(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    factory = { ctx ->
                                        WebView(ctx).apply {
                                            applyProjectSettings(this, latestProject, supportMultiWindow = false)
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    view: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean {
                                                    val uri = request?.url ?: return false
                                                    if (!request.isForMainFrame) return false
                                                    if (isExternalPreviewHost(uri, latestAllowedRoots)) {
                                                        popupVisitedExternal = true
                                                        popupHost = uri.host.orEmpty()
                                                        return false
                                                    }
                                                    if (isAppPreviewHost(uri, latestAllowedRoots) && popupVisitedExternal) {
                                                        returnToMainPreviewWithUrl(uri.toString())
                                                        return true
                                                    }
                                                    return false
                                                }

                                                override fun onPageStarted(
                                                    view: WebView?,
                                                    url: String?,
                                                    favicon: Bitmap?
                                                ) {
                                                    if (!url.isNullOrBlank()) {
                                                        val uri = Uri.parse(url)
                                                        if (isExternalPreviewHost(uri, latestAllowedRoots)) {
                                                            popupVisitedExternal = true
                                                            popupHost = uri.host.orEmpty()
                                                        } else if (isAppPreviewHost(uri, latestAllowedRoots) && popupVisitedExternal) {
                                                            view?.stopLoading()
                                                            returnToMainPreviewWithUrl(url)
                                                            return
                                                        }
                                                    }
                                                    popupCanGoBack = view?.canGoBack() == true
                                                }

                                                override fun onPageFinished(view: WebView?, url: String?) {
                                                    if (!url.isNullOrBlank()) {
                                                        val uri = Uri.parse(url)
                                                        if (isAppPreviewHost(uri, latestAllowedRoots) && popupVisitedExternal) {
                                                            returnToMainPreviewWithUrl(url)
                                                            return
                                                        }
                                                        popupHost = uri.host.orEmpty()
                                                    }
                                                    popupCanGoBack = view?.canGoBack() == true
                                                    popupProgress = 100
                                                }
                                            }
                                            webChromeClient = object : WebChromeClient() {
                                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                                    if (!title.isNullOrBlank()) popupTitle = title
                                                }

                                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                    popupProgress = newProgress
                                                }

                                                override fun onCloseWindow(window: WebView?) {
                                                    closePreviewPopup()
                                                }
                                            }
                                            popupWebViewRef = this
                                            val transport = popupTransportMsg?.obj as? WebView.WebViewTransport
                                            if (transport != null) {
                                                transport.webView = this
                                                popupTransportMsg?.sendToTarget()
                                                popupTransportMsg = null
                                            } else if (!popupUrl.isNullOrBlank()) {
                                                loadUrl(popupUrl!!)
                                            }
                                        }
                                    },
                                    onRelease = { view ->
                                        view.stopLoading()
                                        view.destroy()
                                    }
                                )
                            }
                        }
                    }
                }

                // Branded Launch Splash Overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = showSplash && project.splashScreenEnabled,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(splashColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AppIconBadge(
                                appName = project.appName,
                                iconBgHex = project.iconBgHex,
                                iconGlyphWire = project.iconGlyph,
                                projectKey = project.id.ifBlank { "draft_current" },
                                iconVersion = iconVersion,
                                size = 76.dp,
                                shape = RoundedCornerShape(22.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = project.appName.ifBlank { "Web App" },
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "v${project.versionName}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }
        }

        // Inspector Telemetry Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildString {
                    append(if (project.javascriptEnabled) "JS: ON" else "JS: OFF")
                    append(" • ")
                    append(UserAgentMode.fromWire(project.userAgentMode).label)
                    if (project.customCss.isNotBlank() || project.customJs.isNotBlank()) {
                        append(" • Scripts Injected")
                    }
                },
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (lastLoadDurationMs > 0L) {
                Text(
                    text = "${lastLoadDurationMs}ms",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun applyProjectSettings(
    view: WebView,
    project: WebAppProject,
    supportMultiWindow: Boolean = true
) {
    view.settings.javaScriptEnabled = project.javascriptEnabled
    view.settings.domStorageEnabled = project.domStorageEnabled
    view.settings.builtInZoomControls = project.zoomControlsEnabled
    view.settings.displayZoomControls = false
    view.settings.setSupportZoom(project.zoomControlsEnabled)
    view.settings.loadWithOverviewMode = true
    view.settings.useWideViewPort = true
    view.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    view.settings.setSupportMultipleWindows(supportMultiWindow)
    view.settings.javaScriptCanOpenWindowsAutomatically = supportMultiWindow
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
    when (UserAgentMode.fromWire(project.userAgentMode)) {
        UserAgentMode.DESKTOP -> {
            view.settings.userAgentString =
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        }
        UserAgentMode.CUSTOM -> {
            if (project.customUserAgent.isNotBlank()) {
                view.settings.userAgentString = project.customUserAgent.trim()
            }
        }
        UserAgentMode.MOBILE_DEFAULT -> {
            view.settings.userAgentString = null
        }
    }
}

private fun isAppPreviewHost(uri: Uri?, allowedRoots: Set<String>): Boolean {
    if (uri == null || allowedRoots.isEmpty()) return false
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme != "http" && scheme != "https") return false
    val host = uri.host ?: return false
    return DomainRoutingHelper.isInScopeHost(host, allowedRoots)
}

private fun isExternalPreviewHost(uri: Uri?, allowedRoots: Set<String>): Boolean {
    if (uri == null || allowedRoots.isEmpty()) return false
    val scheme = uri.scheme?.lowercase().orEmpty()
    if (scheme != "http" && scheme != "https") return false
    return !isAppPreviewHost(uri, allowedRoots)
}

private fun injectCustomScripts(view: WebView?, project: WebAppProject) {
    if (view == null || !project.javascriptEnabled) return
    if (project.customCss.isNotBlank()) {
        val escaped = project.customCss
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", " ")
        view.evaluateJavascript(
            "(function(){var s=document.createElement('style');s.innerHTML='$escaped';document.head.appendChild(s);})();",
            null
        )
    }
    if (project.customJs.isNotBlank()) {
        view.evaluateJavascript(project.customJs, null)
    }
}
