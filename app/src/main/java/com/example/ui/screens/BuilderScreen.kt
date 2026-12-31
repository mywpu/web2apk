package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppOrientation
import com.example.data.BottomNavItem
import com.example.data.ExportTarget
import com.example.data.ExternalLinkMode
import com.example.data.IconGlyph
import com.example.data.ProjectStatus
import com.example.data.ProjectValidator
import com.example.data.StatusBarStyle
import com.example.data.UserAgentMode
import com.example.data.WebAppProject
import com.example.ui.BuilderTab
import com.example.ui.components.AppIconBadge
import com.example.ui.components.GroupedSettingsCard
import com.example.ui.components.HexColorSwatchRow
import com.example.ui.components.MetricBadgeChip
import com.example.ui.components.ProjectIconStorage
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.cardBackdropBrush
import com.example.ui.components.glyphVector
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberDraft
import com.example.ui.theme.FrostedCardDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import com.example.ui.theme.SoftPillGray
import com.example.ui.theme.TranslucentCircleDark

import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay

@Composable
fun BuilderScreen(
    project: WebAppProject,
    activeTab: BuilderTab,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    isFetchingIcon: Boolean,
    isFetchingSiteIcons: Boolean,
    iconVersion: Int,
    onSelectTab: (BuilderTab) -> Unit,
    onUpdateDraft: ((WebAppProject) -> WebAppProject) -> Unit,
    onSave: () -> Unit,
    onEnsureSavedThen: ((WebAppProject) -> Unit) -> Unit,
    onBuildRecorded: (WebAppProject, String, ExportTarget, Int, Long) -> Unit,
    onFetchWebsiteIcon: (String, Boolean) -> Unit,
    onFetchSingleSiteIcon: (String, String) -> Unit,
    onFetchAllSiteIcons: () -> Unit,
    onCreateBundleCollageIcon: () -> Unit,
    onCustomIconUpdated: () -> Unit,
    onShowMessage: (String) -> Unit,
    onNavigateBackToProjects: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    BackHandler { onNavigateBackToProjects() }

    // Automatically fetch website icon whenever user enters a new real domain
    var lastAutoFetchedHost by remember(project.id) { mutableStateOf("") }
    LaunchedEffect(project.websiteUrl) {
        val normalized = ProjectValidator.normalizeUrl(project.websiteUrl)
        val host = runCatching { java.net.URI(normalized).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.contains(".") && host != "example.com" && host != lastAutoFetchedHost) {
            delay(900L)
            lastAutoFetchedHost = host
            onFetchWebsiteIcon(normalized, true)
        }
    }

    val compactHeader = activeTab == BuilderTab.PREVIEW

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .statusBarsPadding()
        ) {
            if (compactHeader) {
                CompactBuilderHeader(
                    project = project,
                    hasUnsavedChanges = hasUnsavedChanges,
                    isSaving = isSaving,
                    onBack = onNavigateBackToProjects,
                    onSave = onSave
                )
            } else {
                DetailHeroCard(
                    project = project,
                    hasUnsavedChanges = hasUnsavedChanges,
                    isSaving = isSaving,
                    iconVersion = iconVersion,
                    onBack = onNavigateBackToProjects,
                    onSave = onSave
                )
            }

            // Minimalist Typographic Tab Row ("Overview   Design   WebView   Preview   Code")
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (compactHeader) 4.dp else 16.dp, bottom = 6.dp),
                contentPadding = PaddingValues(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(BuilderTab.entries, key = { it.name }) { tab ->
                    val selected = activeTab == tab
                    Text(
                        text = s.builderTabLabel(tab),
                        fontSize = if (selected) 18.sp else 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) MatteBlack else MutedGrayText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                            .testTag("builder_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Main Tab Content
            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    BuilderTab.SETUP -> SetupTabContent(
                        project = project,
                        iconVersion = iconVersion,
                        isFetchingIcon = isFetchingIcon,
                        isFetchingSiteIcons = isFetchingSiteIcons,
                        onUpdateDraft = onUpdateDraft,
                        onFetchWebsiteIcon = { onFetchWebsiteIcon(project.websiteUrl, false) },
                        onFetchSingleSiteIcon = onFetchSingleSiteIcon,
                        onFetchAllSiteIcons = onFetchAllSiteIcons,
                        onCreateBundleCollageIcon = onCreateBundleCollageIcon
                    )
                    BuilderTab.DESIGN -> DesignTabContent(
                        project = project,
                        iconVersion = iconVersion,
                        isFetchingIcon = isFetchingIcon,
                        onUpdateDraft = onUpdateDraft,
                        onFetchWebsiteIcon = { onFetchWebsiteIcon(project.websiteUrl, false) },
                        onCustomIconUpdated = onCustomIconUpdated,
                        onShowMessage = onShowMessage
                    )
                    BuilderTab.ENGINE -> EngineTabContent(
                        project = project,
                        onUpdateDraft = onUpdateDraft,
                        onShowMessage = onShowMessage
                    )
                    BuilderTab.PREVIEW -> LivePreviewPane(
                        project = project,
                        iconVersion = iconVersion
                    )
                    BuilderTab.EXPORT -> CodeExportPane(
                        project = project,
                        iconVersion = iconVersion,
                        onEnsureSavedThen = onEnsureSavedThen,
                        onBuildRecorded = onBuildRecorded,
                        onShowMessage = onShowMessage
                    )
                }
            }

            // Full-Width Matte Black Bottom CTA ("Build & Export APK")
            if (activeTab != BuilderTab.EXPORT) {
                Surface(
                    color = PureWhite,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 22.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = { onSelectTab(BuilderTab.EXPORT) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("bottom_export_cta_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MatteBlack,
                                contentColor = PureWhite
                            )
                        ) {
                            Text(
                                text = s.buildExportApk,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun DetailHeroCard(
    project: WebAppProject,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    iconVersion: Int,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val heroShape = RoundedCornerShape(28.dp)
    val hostLabel = remember(project.websiteUrl) {
        runCatching {
            java.net.URI(project.websiteUrl).host?.removePrefix("www.")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: project.packageName
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .height(228.dp)
            .shadow(
                elevation = 14.dp,
                shape = heroShape,
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.16f)
            )
            .clip(heroShape)
            .background(cardBackdropBrush(project.primaryColorHex))
    ) {
        CardScenicOverlay()

        // Centered App Icon
        AppIconBadge(
            appName = project.appName,
            iconBgHex = project.iconBgHex,
            iconGlyphWire = project.iconGlyph,
            projectKey = project.id.ifBlank { "draft_current" },
            iconVersion = iconVersion,
            size = 58.dp,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 44.dp)
        )

        // Floating Back Circle (Top-Left)
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .testTag("builder_back_button"),
            color = TranslucentCircleDark,
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back to apps",
                    tint = PureWhite,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Floating Save / Bookmark Circle (Top-Right)
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Surface(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isSaving, onClick = onSave)
                    .testTag("save_project_button"),
                color = TranslucentCircleDark,
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PureWhite,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (!hasUnsavedChanges && project.id.isNotBlank()) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = if (project.id.isBlank()) "Create and save app" else "Save app changes",
                            tint = PureWhite,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
            if ((hasUnsavedChanges || project.id.isBlank()) && !isSaving) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(AmberDraft)
                )
            }
        }

        // Frosted Dark Bottom Info Bar (Matches Andes Mountain / Price overlay)
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(14.dp),
            color = FrostedCardDark,
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.appName.ifBlank { LocalAppStrings.current.untitledApp },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = PureWhite.copy(alpha = 0.78f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = hostLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.80f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Version",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite.copy(alpha = 0.68f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "v${project.versionName}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactBuilderHeader(
    project: WebAppProject,
    hasUnsavedChanges: Boolean,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .testTag("builder_back_button"),
            color = SoftPillGray,
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back to apps",
                    tint = MatteBlack,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = project.appName.ifBlank { "Live Preview" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MatteBlack,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = project.packageName,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MutedGrayText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .clickable(enabled = !isSaving, onClick = onSave)
                .testTag("save_project_button"),
            color = SoftPillGray,
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MatteBlack,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = if (!hasUnsavedChanges && project.id.isNotBlank()) {
                            Icons.Rounded.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = "Save app",
                        tint = MatteBlack,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PillOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = if (selected) MatteBlack else SoftPillGray,
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) PureWhite else MutedGrayText,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupTabContent(
    project: WebAppProject,
    iconVersion: Int,
    isFetchingIcon: Boolean,
    isFetchingSiteIcons: Boolean,
    onUpdateDraft: ((WebAppProject) -> WebAppProject) -> Unit,
    onFetchWebsiteIcon: () -> Unit,
    onFetchSingleSiteIcon: (String, String) -> Unit,
    onFetchAllSiteIcons: () -> Unit,
    onCreateBundleCollageIcon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val isPackageValid = ProjectValidator.PACKAGE_NAME_REGEX.matches(project.packageName.trim())

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 3 Metric Icon Tiles
        item(key = "metric_badges") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricBadgeChip(icon = Icons.Rounded.Android, label = "API 35")
                MetricBadgeChip(
                    icon = Icons.Rounded.Code,
                    label = if (project.javascriptEnabled) "JS On" else "JS Off"
                )
                MetricBadgeChip(icon = Icons.Rounded.VerifiedUser, label = s.signedApkBadge)
            }
        }

        item(key = "identity_group") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.appIdentity)
                GroupedSettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        OutlinedTextField(
                            value = project.websiteUrl,
                            onValueChange = { url -> onUpdateDraft { it.copy(websiteUrl = url.take(500)) } },
                            label = { Text(s.websiteUrl) },
                            placeholder = { Text("https://example.com") },
                            supportingText = {
                                Text(
                                    if (isFetchingIcon) s.fetchingWebsiteIcon
                                    else s.websiteIconAutoApplied
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = onFetchWebsiteIcon,
                                    enabled = !isFetchingIcon,
                                    modifier = Modifier.testTag("fetch_url_icon_inline_button")
                                ) {
                                    if (isFetchingIcon) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MatteBlack
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Image,
                                            contentDescription = "Fetch website icon from URL",
                                            tint = MatteBlack
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_url_input")
                        )

                        OutlinedTextField(
                            value = project.appName,
                            onValueChange = { name -> onUpdateDraft { it.copy(appName = name.take(30)) } },
                            label = { Text(s.appName) },
                            supportingText = { Text(s.charactersCount(project.appName.trim().length)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_app_name_input")
                        )

                        OutlinedTextField(
                            value = project.packageName,
                            onValueChange = { pkg ->
                                onUpdateDraft { it.copy(packageName = pkg.lowercase().replace(" ", "").take(100)) }
                            },
                            label = { Text(s.packageId) },
                            isError = project.packageName.isNotBlank() && !isPackageValid,
                            supportingText = {
                                Text(
                                    if (isPackageValid) "Android applicationId"
                                    else s.packageIdHint
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val generated = ProjectValidator.generatePackageName(
                                            project.appName,
                                            project.websiteUrl
                                        )
                                        onUpdateDraft { it.copy(packageName = generated) }
                                    }
                                ) {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = s.packageId)
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_package_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = project.versionName,
                                onValueChange = { ver -> onUpdateDraft { it.copy(versionName = ver.take(20)) } },
                                label = { Text(s.versionName) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = project.versionCode.toString(),
                                onValueChange = { codeStr ->
                                    val parsed = codeStr.filter { it.isDigit() }.toLongOrNull() ?: 1L
                                    onUpdateDraft { it.copy(versionCode = parsed.coerceIn(1L, 100000L)) }
                                },
                                label = { Text(s.versionCode) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        item(key = "grouped_sites_group") {
            GroupedSitesSection(
                project = project,
                iconVersion = iconVersion,
                isFetchingSiteIcons = isFetchingSiteIcons,
                onUpdateDraft = onUpdateDraft,
                onFetchSingleSiteIcon = onFetchSingleSiteIcon,
                onFetchAllSiteIcons = onFetchAllSiteIcons,
                onCreateBundleCollageIcon = onCreateBundleCollageIcon
            )
        }

        item(key = "behavior_group") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.manifestAndStatus)
                GroupedSettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                s.screenOrientation,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MatteBlack
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppOrientation.entries.forEach { mode ->
                                    PillOptionChip(
                                        label = s.orientationLabel(mode),
                                        selected = project.orientation == mode.wire,
                                        onClick = { onUpdateDraft { it.copy(orientation = mode.wire) } }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = SoftBorderGray)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                s.projectStatus,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MatteBlack
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProjectStatus.entries.forEach { st ->
                                    PillOptionChip(
                                        label = s.statusLabel(st),
                                        selected = project.status == st.wire,
                                        onClick = { onUpdateDraft { it.copy(status = st.wire) } }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesignTabContent(
    project: WebAppProject,
    iconVersion: Int,
    isFetchingIcon: Boolean,
    onUpdateDraft: ((WebAppProject) -> WebAppProject) -> Unit,
    onFetchWebsiteIcon: () -> Unit,
    onCustomIconUpdated: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val projectKey = project.id.ifBlank { "draft_current" }
    val hasCustomImage = remember(projectKey, iconVersion) {
        ProjectIconStorage.iconFile(context, projectKey).let { it.exists() && it.length() > 0L }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = ProjectIconStorage.savePickedIcon(context, projectKey, uri)
            if (saved) {
                onCustomIconUpdated()
                onShowMessage("Custom icon set for APK export")
            } else {
                onShowMessage("Could not process selected image")
            }
        }
    }

    var newTabLabel by remember { mutableStateOf("") }
    var newTabPath by remember { mutableStateOf("/") }
    val parsedTabs = remember(project.bottomNavEntries) {
        project.bottomNavEntries.map { BottomNavItem.fromWire(it) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "icon_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.launcherIcon)
                GroupedSettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AppIconBadge(
                                appName = project.appName,
                                iconBgHex = project.iconBgHex,
                                iconGlyphWire = project.iconGlyph,
                                projectKey = projectKey,
                                iconVersion = iconVersion,
                                size = 56.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                            AppIconBadge(
                                appName = project.appName,
                                iconBgHex = project.iconBgHex,
                                iconGlyphWire = project.iconGlyph,
                                projectKey = projectKey,
                                iconVersion = iconVersion,
                                size = 56.dp,
                                shape = CircleShape
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = onFetchWebsiteIcon,
                                    enabled = !isFetchingIcon,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MatteBlack,
                                        contentColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("fetch_website_icon_button")
                                ) {
                                    if (isFetchingIcon) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = PureWhite
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(s.fetchFromUrl, maxLines = 1)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, SoftBorderGray),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pick_custom_icon_button")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.uploadPng, maxLines = 1, color = MatteBlack)
                                }
                                if (hasCustomImage) {
                                    TextButton(
                                        onClick = {
                                            ProjectIconStorage.removeCustomIcon(context, projectKey)
                                            onCustomIconUpdated()
                                            onShowMessage("Switched to vector icon")
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(s.resetToVector, color = MutedGrayText)
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = SoftBorderGray)

                        HexColorSwatchRow(
                            label = s.iconBackground,
                            selectedHex = project.iconBgHex,
                            onSelectHex = { hex -> onUpdateDraft { it.copy(iconBgHex = hex) } }
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.glyph, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconGlyph.entries.forEach { glyph ->
                                    val selected = project.iconGlyph == glyph.wire
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onUpdateDraft { it.copy(iconGlyph = glyph.wire) } },
                                        color = if (selected) MatteBlack else SoftPillGray,
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = glyphVector(glyph),
                                                contentDescription = glyph.label,
                                                tint = if (selected) PureWhite else MutedGrayText,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                glyph.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) PureWhite else MutedGrayText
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

        item(key = "theme_splash") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.themeAndSplash)
                GroupedSettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HexColorSwatchRow(
                            label = "Primary & Toolbar Color",
                            selectedHex = project.primaryColorHex,
                            onSelectHex = { hex -> onUpdateDraft { it.copy(primaryColorHex = hex) } }
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBarStyle.entries.forEach { style ->
                                PillOptionChip(
                                    label = style.label,
                                    selected = project.statusBarStyle == style.wire,
                                    onClick = { onUpdateDraft { it.copy(statusBarStyle = style.wire) } }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = SoftBorderGray)

                    SettingSwitchRow(
                        title = s.launchSplashScreen,
                        subtitle = s.launchSplashSubtitle,
                        checked = project.splashScreenEnabled,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(splashScreenEnabled = v) } },
                        testTag = "switch_splash_screen",
                        showDivider = project.splashScreenEnabled
                    )

                    if (project.splashScreenEnabled) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HexColorSwatchRow(
                                label = "Splash Background",
                                selectedHex = project.splashColorHex,
                                onSelectHex = { hex -> onUpdateDraft { it.copy(splashColorHex = hex) } }
                            )
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(s.duration, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${project.splashDurationMs} ms",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedGrayText
                                    )
                                }
                                Slider(
                                    value = project.splashDurationMs.toFloat(),
                                    onValueChange = { value ->
                                        val snapped = ((value / 100f).toInt() * 100L).coerceIn(500L, 4000L)
                                        onUpdateDraft { it.copy(splashDurationMs = snapped) }
                                    },
                                    valueRange = 500f..4000f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MatteBlack,
                                        activeTrackColor = MatteBlack
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "chrome_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Navigation Chrome")
                GroupedSettingsCard {
                    SettingSwitchRow(
                        title = "Immersive Fullscreen",
                        subtitle = "Hides Android status and navigation bars",
                        checked = project.fullscreenMode,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(fullscreenMode = v) } },
                        testTag = "switch_fullscreen"
                    )
                    SettingSwitchRow(
                        title = "Bottom Navigation Bar",
                        subtitle = "Up to 4 native tabs linked to URL paths",
                        checked = project.showBottomNav,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(showBottomNav = v) } },
                        testTag = "switch_bottom_nav",
                        showDivider = project.showBottomNav
                    )

                    if (project.showBottomNav) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            parsedTabs.forEachIndexed { index, tab ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, SoftBorderGray, RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tab.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = tab.path,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedGrayText
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = project.bottomNavEntries.toMutableList().apply { removeAt(index) }
                                            onUpdateDraft { it.copy(bottomNavEntries = updated) }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Remove tab ${tab.label}")
                                    }
                                }
                            }

                            if (parsedTabs.size < 4) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = newTabLabel,
                                        onValueChange = { newTabLabel = it.take(20) },
                                        label = { Text("Label") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    OutlinedTextField(
                                        value = newTabPath,
                                        onValueChange = { newTabPath = it.take(80) },
                                        label = { Text("Path") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (newTabLabel.isNotBlank()) {
                                                val item = BottomNavItem(
                                                    label = newTabLabel.trim(),
                                                    path = newTabPath.trim().ifEmpty { "/" }
                                                )
                                                onUpdateDraft {
                                                    it.copy(bottomNavEntries = (it.bottomNavEntries + item.toWire()).take(4))
                                                }
                                                newTabLabel = ""
                                                newTabPath = "/"
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Add bottom tab")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EngineTabContent(
    project: WebAppProject,
    onUpdateDraft: ((WebAppProject) -> WebAppProject) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "webview_group") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.webviewRuntime)
                GroupedSettingsCard {
                    SettingSwitchRow(
                        title = s.javascriptTitle,
                        subtitle = s.javascriptSubtitle,
                        checked = project.javascriptEnabled,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(javascriptEnabled = v) } },
                        testTag = "switch_javascript"
                    )
                    SettingSwitchRow(
                        title = s.domStorageTitle,
                        subtitle = s.domStorageSubtitle,
                        checked = project.domStorageEnabled,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(domStorageEnabled = v) } },
                        testTag = "switch_dom_storage"
                    )
                    SettingSwitchRow(
                        title = s.pullToRefreshTitle,
                        subtitle = s.pullToRefreshSubtitle,
                        checked = project.pullToRefreshEnabled,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(pullToRefreshEnabled = v) } },
                        testTag = "switch_pull_refresh"
                    )
                    SettingSwitchRow(
                        title = s.pinchZoomTitle,
                        subtitle = s.pinchZoomSubtitle,
                        checked = project.zoomControlsEnabled,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(zoomControlsEnabled = v) } },
                        testTag = "switch_zoom_controls",
                        showDivider = false
                    )
                }
            }
        }

        item(key = "routing_ua_group") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.linksAndUserAgent)
                GroupedSettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.externalDomains, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExternalLinkMode.entries.forEach { mode ->
                                    PillOptionChip(
                                        label = s.externalLinkLabel(mode),
                                        selected = project.externalLinkMode == mode.wire,
                                        onClick = { onUpdateDraft { it.copy(externalLinkMode = mode.wire) } }
                                    )
                                }
                            }
                            Text(
                                text = s.externalLinkDesc(ExternalLinkMode.fromWire(project.externalLinkMode)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText
                            )
                        }

                        HorizontalDivider(color = SoftBorderGray)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.allowedDomainsTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(
                                value = project.allowedDomains,
                                onValueChange = { domains -> onUpdateDraft { it.copy(allowedDomains = domains.take(1000)) } },
                                placeholder = { Text("docs.example.com, auth.partner.io") },
                                supportingText = { Text(s.allowedDomainsHint) },
                                minLines = 1,
                                maxLines = 3,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("allowed_domains_input")
                            )
                        }

                        HorizontalDivider(color = SoftBorderGray)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(s.userAgent, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserAgentMode.entries.forEach { mode ->
                                    PillOptionChip(
                                        label = mode.label,
                                        selected = project.userAgentMode == mode.wire,
                                        onClick = { onUpdateDraft { it.copy(userAgentMode = mode.wire) } }
                                    )
                                }
                            }
                            if (project.userAgentMode == UserAgentMode.CUSTOM.wire) {
                                OutlinedTextField(
                                    value = project.customUserAgent,
                                    onValueChange = { ua -> onUpdateDraft { it.copy(customUserAgent = ua.take(300)) } },
                                    label = { Text(s.userAgent) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "permissions_group") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SectionHeader(title = s.appRuntimePermissions)
                    Text(
                        text = s.permissionsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText
                    )
                }
                GroupedSettingsCard {
                    SettingSwitchRow(
                        title = s.fileUploads,
                        subtitle = s.fileUploadsSubtitle,
                        checked = project.permFileUpload,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(permFileUpload = v) } },
                        testTag = "switch_perm_upload"
                    )
                    SettingSwitchRow(
                        title = s.camera,
                        subtitle = s.cameraSubtitle,
                        checked = project.permCamera,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(permCamera = v) } },
                        testTag = "switch_perm_camera"
                    )
                    SettingSwitchRow(
                        title = s.location,
                        subtitle = s.locationSubtitle,
                        checked = project.permLocation,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(permLocation = v) } },
                        testTag = "switch_perm_location"
                    )
                    SettingSwitchRow(
                        title = s.microphone,
                        subtitle = s.microphoneSubtitle,
                        checked = project.permMicrophone,
                        onCheckedChange = { v -> onUpdateDraft { it.copy(permMicrophone = v) } },
                        testTag = "switch_perm_mic",
                        showDivider = false
                    )
                }
            }
        }

        item(key = "bg_web_messages") {
            WebPushSettingsSection(
                project = project,
                onUpdateDraft = onUpdateDraft,
                onShowMessage = onShowMessage
            )
        }

        item(key = "script_injection") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.cssJsInjection)
                GroupedSettingsCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = project.customCss,
                            onValueChange = { css -> onUpdateDraft { it.copy(customCss = css.take(4000)) } },
                            label = { Text(s.customCss) },
                            placeholder = { Text("header { display: none !important; }") },
                            minLines = 3,
                            maxLines = 6,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_css_input")
                        )
                        OutlinedTextField(
                            value = project.customJs,
                            onValueChange = { js -> onUpdateDraft { it.copy(customJs = js.take(4000)) } },
                            label = { Text(s.customJs) },
                            placeholder = { Text("console.log('App ready');") },
                            minLines = 3,
                            maxLines = 6,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_js_input")
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
