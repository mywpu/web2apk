package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.BuildRecord
import com.example.data.ProjectStatus
import com.example.data.StarterBlueprint
import com.example.data.StarterBlueprints
import com.example.data.WebAppProject
import com.example.ui.BuilderTab
import com.example.ui.UiState
import com.example.ui.components.AppIconBadge
import com.example.ui.components.ProjectStatusPill
import com.example.ui.components.cardBackdropBrush
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.FrostedCardDark
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import com.example.ui.theme.SoftPillGray
import com.example.ui.theme.TranslucentCircleDark

private const val FILTER_TEMPLATES = "TEMPLATES"

@Composable
fun ProjectsDashboardScreen(
    userFirstName: String,
    userInitial: String,
    userPhotoUrl: String?,
    projectsState: UiState<List<WebAppProject>>,
    buildsState: UiState<List<BuildRecord>>,
    searchQuery: String,
    statusFilter: String?,
    iconVersion: Int,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (String?) -> Unit,
    onQuickStartUrl: (String) -> Unit,
    onStartBlueprint: (StarterBlueprint) -> Unit,
    onOpenProject: (WebAppProject, BuilderTab) -> Unit,
    onDuplicateProject: (WebAppProject) -> Unit,
    onDeleteProject: (WebAppProject) -> Unit,
    onLanguageClick: () -> Unit,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    var projectPendingDelete by remember { mutableStateOf<WebAppProject?>(null) }
    var showQuickCreateDialog by remember { mutableStateOf(false) }
    var quickUrlInput by remember { mutableStateOf("") }

    val projectsList = (projectsState as? UiState.Success)?.data.orEmpty()
    val totalBuilds = (buildsState as? UiState.Success)?.data?.size ?: 0
    val showingTemplatesOnly = statusFilter == FILTER_TEMPLATES

    val filteredProjects = remember(projectsList, searchQuery, statusFilter) {
        if (statusFilter == FILTER_TEMPLATES) {
            emptyList()
        } else {
            projectsList.filter { project ->
                val matchesQuery = searchQuery.isBlank() ||
                    project.appName.contains(searchQuery, ignoreCase = true) ||
                    project.packageName.contains(searchQuery, ignoreCase = true) ||
                    project.websiteUrl.contains(searchQuery, ignoreCase = true)
                val matchesStatus = statusFilter == null || project.status == statusFilter
                matchesQuery && matchesStatus
            }
        }
    }

    val looksLikeUrl = remember(searchQuery) {
        val trimmed = searchQuery.trim()
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            (trimmed.contains(".") && !trimmed.contains(" ") && trimmed.length >= 4)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Greeting Header ("Hi, Name 👋" + Avatar)
            item(key = "greeting_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.greeting,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MatteBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (projectsList.isEmpty()) {
                                s.homeSubtitleEmpty
                            } else {
                                s.homeSubtitleStats(projectsList.size, totalBuilds)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MutedGrayText
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onLanguageClick)
                                .testTag("language_picker_button"),
                            color = SoftPillGray,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, SoftBorderGray)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = s.languageTitle,
                                    tint = MatteBlack,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onAvatarClick)
                                .testTag("account_avatar_button"),
                            color = SoftPillGray,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, SoftBorderGray)
                        ) {
                            if (!userPhotoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = userPhotoUrl,
                                    contentDescription = s.workspaceTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = userInitial,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MatteBlack
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Rounded Capsule Search / Quick-URL Bar
            item(key = "capsule_search_bar") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = PureWhite,
                    border = BorderStroke(1.dp, SoftBorderGray)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 20.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = s.searchPlaceholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedGrayText
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MatteBlack,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(MatteBlack),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = {
                                        if (looksLikeUrl) {
                                            val url = searchQuery.trim()
                                            onSearchChange("")
                                            onQuickStartUrl(url)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("projects_search_input")
                            )
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .width(1.dp)
                                .height(24.dp)
                                .background(SoftBorderGray)
                        )

                        IconButton(
                            onClick = {
                                if (looksLikeUrl) {
                                    val url = searchQuery.trim()
                                    onSearchChange("")
                                    onQuickStartUrl(url)
                                } else {
                                    quickUrlInput = ""
                                    showQuickCreateDialog = true
                                }
                            },
                            modifier = Modifier.testTag("quick_start_go_button")
                        ) {
                            Icon(
                                imageVector = if (looksLikeUrl) {
                                    Icons.AutoMirrored.Rounded.ArrowForward
                                } else {
                                    Icons.Rounded.Tune
                                },
                                contentDescription = if (looksLikeUrl) {
                                    "Create app from URL"
                                } else {
                                    "Create new app"
                                },
                                tint = MatteBlack,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Section Header ("Your apps" / "Starter templates" + "+ New app")
            item(key = "section_header_and_pills") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showingTemplatesOnly || projectsList.isEmpty()) {
                                s.starterTemplates
                            } else {
                                s.yourApps
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MatteBlack
                        )
                        Text(
                            text = s.newApp,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MutedGrayText,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    quickUrlInput = ""
                                    showQuickCreateDialog = true
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("new_app_text_button")
                        )
                    }

                    // Filter Pills (Matte Black Active / Soft Gray Inactive)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 22.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val pills = listOf(
                            Triple(s.filterAll, null as String?, "filter_all"),
                            Triple(s.filterReady, ProjectStatus.READY.wire, "filter_ready"),
                            Triple(s.filterDraft, ProjectStatus.DRAFT.wire, "filter_draft"),
                            Triple(s.filterTemplates, FILTER_TEMPLATES, "filter_templates")
                        )
                        items(pills, key = { it.third }) { (label, filterValue, tag) ->
                            val selected = statusFilter == filterValue
                            CategoryPill(
                                label = label,
                                selected = selected,
                                onClick = { onStatusFilterChange(filterValue) },
                                testTag = tag
                            )
                        }
                    }
                }
            }

            // Main Visual Carousel Area
            when (projectsState) {
                is UiState.Loading -> {
                    item(key = "loading_projects") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = MatteBlack,
                                strokeWidth = 2.5.dp
                            )
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "error_projects") {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp)
                        ) {
                            Text(
                                text = projectsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (showingTemplatesOnly || projectsList.isEmpty()) {
                        item(key = "templates_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                items(StarterBlueprints.all, key = { it.id }) { blueprint ->
                                    BlueprintVisualCard(
                                        blueprint = blueprint,
                                        onClick = { onStartBlueprint(blueprint) }
                                    )
                                }
                            }
                        }

                        if (projectsList.isEmpty()) {
                            item(key = "empty_hint") {
                                Surface(
                                    color = SoftPillGray,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable {
                                            quickUrlInput = ""
                                            showQuickCreateDialog = true
                                        }
                                        .testTag("empty_create_project_button")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = s.haveOwnUrl,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MatteBlack
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = s.tapStarterHint,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MutedGrayText
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MatteBlack),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = s.createApp,
                                                tint = PureWhite,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else if (filteredProjects.isEmpty()) {
                        item(key = "no_matches") {
                            Surface(
                                color = SoftPillGray,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = s.noMatchingApps,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MatteBlack
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = s.tryDifferentFilter,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedGrayText
                                    )
                                }
                            }
                        }
                    } else {
                        // Tall Visual Carousel for User Projects
                        item(key = "projects_carousel") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                items(filteredProjects, key = { it.id }) { project ->
                                    ProjectVisualCard(
                                        project = project,
                                        iconVersion = iconVersion,
                                        onOpen = { onOpenProject(project, BuilderTab.SETUP) },
                                        onPreview = { onOpenProject(project, BuilderTab.PREVIEW) },
                                        onDuplicate = { onDuplicateProject(project) },
                                        onDelete = { projectPendingDelete = project }
                                    )
                                }
                            }
                        }

                        // Compact Starter Blueprints Row Below
                        item(key = "starter_blueprints_compact") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = s.quickStarters,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MatteBlack,
                                    modifier = Modifier.padding(horizontal = 22.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 22.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(StarterBlueprints.all, key = { it.id }) { blueprint ->
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { onStartBlueprint(blueprint) }
                                                .testTag("blueprint_${blueprint.id}"),
                                            color = SoftPillGray,
                                            shape = RoundedCornerShape(16.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                AppIconBadge(
                                                    appName = blueprint.title,
                                                    iconBgHex = blueprint.iconBgHex,
                                                    iconGlyphWire = blueprint.iconGlyph.wire,
                                                    projectKey = "bp_${blueprint.id}",
                                                    size = 24.dp,
                                                    shape = RoundedCornerShape(7.dp)
                                                )
                                                Text(
                                                    text = blueprint.title,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MatteBlack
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
        }
    }

    if (showQuickCreateDialog) {
        AlertDialog(
            onDismissRequest = { showQuickCreateDialog = false },
            containerColor = PureWhite,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = s.newAndroidApp,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MatteBlack
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.enterWebsiteUrlPrompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrayText
                    )
                    OutlinedTextField(
                        value = quickUrlInput,
                        onValueChange = { quickUrlInput = it },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_start_url_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showQuickCreateDialog = false
                        onQuickStartUrl(quickUrlInput)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatteBlack,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier.testTag("confirm_quick_create_button")
                ) {
                    Text(s.createApp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickCreateDialog = false }) {
                    Text(s.cancel, color = MutedGrayText)
                }
            }
        )
    }

    projectPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { projectPendingDelete = null },
            containerColor = PureWhite,
            shape = RoundedCornerShape(24.dp),
            title = { Text(s.deleteAppTitle, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    s.deleteAppMessage(pending.appName, pending.packageName),
                    color = MutedGrayText
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProject(pending)
                        projectPendingDelete = null
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier.testTag("confirm_delete_project")
                ) {
                    Text(s.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectPendingDelete = null }) {
                    Text(s.cancel, color = MutedGrayText)
                }
            }
        )
    }
}

@Composable
private fun CategoryPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val shape = RoundedCornerShape(18.dp)
    Surface(
        modifier = Modifier
            .height(44.dp)
            .then(
                if (selected) {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.22f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (selected) MatteBlack else SoftPillGray,
        shape = shape
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) PureWhite else MutedGrayText
            )
        }
    }
}

@Composable
private fun ProjectVisualCard(
    project: WebAppProject,
    iconVersion: Int,
    onOpen: () -> Unit,
    onPreview: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(26.dp)
    val hostLabel = remember(project.websiteUrl) {
        runCatching {
            java.net.URI(project.websiteUrl).host?.removePrefix("www.")
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: project.websiteUrl.removePrefix("https://").removePrefix("http://")
    }

    Box(
        modifier = Modifier
            .width(256.dp)
            .height(344.dp)
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.14f),
                spotColor = Color.Black.copy(alpha = 0.14f)
            )
            .clip(cardShape)
            .background(cardBackdropBrush(project.primaryColorHex))
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.id}")
    ) {
        CardScenicOverlay()

        // Center Floating App Icon Badge
        AppIconBadge(
            appName = project.appName,
            iconBgHex = project.iconBgHex,
            iconGlyphWire = project.iconGlyph,
            projectKey = project.id,
            iconVersion = iconVersion,
            size = 66.dp,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 52.dp)
        )

        // Top-right Translucent Action Circle
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { menuExpanded = true },
                color = TranslucentCircleDark,
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "More actions for ${project.appName}",
                        tint = PureWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Live Preview") },
                    leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onPreview()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Duplicate") },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onDuplicate()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }

        // Bottom Frosted Dark Glass Overlay Card
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(14.dp),
            color = FrostedCardDark,
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = project.appName.ifBlank { LocalAppStrings.current.untitledApp },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "v${project.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = PureWhite.copy(alpha = 0.75f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = hostLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ProjectStatusPill(statusWire = project.status)
                }
            }
        }
    }
}

@Composable
private fun BlueprintVisualCard(
    blueprint: StarterBlueprint,
    onClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(26.dp)

    Box(
        modifier = Modifier
            .width(256.dp)
            .height(344.dp)
            .shadow(
                elevation = 12.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = 0.14f),
                spotColor = Color.Black.copy(alpha = 0.14f)
            )
            .clip(cardShape)
            .background(cardBackdropBrush(blueprint.primaryColorHex))
            .clickable(onClick = onClick)
            .testTag("blueprint_${blueprint.id}")
    ) {
        CardScenicOverlay()

        AppIconBadge(
            appName = blueprint.title,
            iconBgHex = blueprint.iconBgHex,
            iconGlyphWire = blueprint.iconGlyph.wire,
            projectKey = "bp_${blueprint.id}",
            size = 66.dp,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 52.dp)
        )

        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(40.dp),
            color = TranslucentCircleDark,
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Use ${blueprint.title} template",
                    tint = PureWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(14.dp),
            color = FrostedCardDark,
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = blueprint.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = blueprint.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = PureWhite.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Starter",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CardScenicOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Subtle atmospheric horizon arcs
        drawCircle(
            color = Color.White.copy(alpha = 0.11f),
            radius = w * 0.62f,
            center = Offset(w * 0.18f, h * 0.12f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = w * 0.48f,
            center = Offset(w * 0.86f, h * 0.28f)
        )

        val backRidge = Path().apply {
            moveTo(0f, h * 0.68f)
            quadraticTo(w * 0.30f, h * 0.50f, w * 0.60f, h * 0.64f)
            quadraticTo(w * 0.82f, h * 0.74f, w, h * 0.58f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = backRidge, color = Color.Black.copy(alpha = 0.14f))

        val frontRidge = Path().apply {
            moveTo(0f, h * 0.78f)
            quadraticTo(w * 0.42f, h * 0.64f, w * 0.76f, h * 0.76f)
            quadraticTo(w * 0.90f, h * 0.81f, w, h * 0.74f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = frontRidge, color = Color.Black.copy(alpha = 0.22f))
    }
}
