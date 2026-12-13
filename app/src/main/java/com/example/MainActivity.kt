package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.Web2ApkRepository
import com.example.ui.BuilderTab
import com.example.ui.StudioDestination
import com.example.ui.UiState
import com.example.ui.Web2ApkViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BuilderScreen
import com.example.ui.screens.BuildsHistoryScreen
import com.example.ui.screens.ProjectsDashboardScreen
import com.example.ui.theme.ActiveNavDotRed
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import com.example.ui.theme.Web2ApkTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            Web2ApkTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            Web2ApkStudioShell(
                currentUser = user,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun Web2ApkStudioShell(
    currentUser: FirebaseUser,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    var showAccountDialog by remember { mutableStateOf(false) }

    val viewModel: Web2ApkViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                Web2ApkViewModel(Web2ApkRepository(db), currentUser.uid)
            }
        }
    )

    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val buildsState by viewModel.buildsState.collectAsStateWithLifecycle()
    val destination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val builderTab by viewModel.builderTab.collectAsStateWithLifecycle()
    val draftProject by viewModel.draftProject.collectAsStateWithLifecycle()
    val hasUnsavedChanges by viewModel.hasUnsavedChanges.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val isFetchingIcon by viewModel.isFetchingIcon.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val iconVersion by viewModel.iconVersion.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val userFirstName = remember(currentUser) {
        val raw = currentUser.displayName?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            raw.substringBefore(" ")
        } else {
            currentUser.email?.substringBefore("@")?.replaceFirstChar { it.uppercase() } ?: "Maker"
        }
    }
    val userInitial = remember(userFirstName) {
        userFirstName.firstOrNull()?.uppercaseChar()?.toString() ?: "M"
    }
    val userPhotoUrl = remember(currentUser) {
        currentUser.photoUrl?.toString()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PureWhite)
    ) {
        val useNavRail = maxWidth >= 600.dp
        val showCompactBottomBar = !useNavRail && destination != StudioDestination.BUILDER

        Scaffold(
            containerColor = PureWhite,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showCompactBottomBar) {
                    MinimalistBottomNavBar(
                        currentDestination = destination,
                        accountDialogOpen = showAccountDialog,
                        onSelectDestination = { viewModel.navigateTo(it) },
                        onOpenAccount = { showAccountDialog = true }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding(),
                        containerColor = PureWhite
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        StudioDestination.entries.forEach { dest ->
                            val selected = destination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(dest) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                                icon = {
                                    Icon(
                                        imageVector = destinationIcon(dest, selected),
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        NavigationRailItem(
                            selected = showAccountDialog,
                            onClick = { showAccountDialog = true },
                            modifier = Modifier.testTag("rail_account"),
                            icon = {
                                Icon(
                                    imageVector = if (showAccountDialog) Icons.Rounded.Person else Icons.Outlined.Person,
                                    contentDescription = "Account"
                                )
                            },
                            label = { Text("Account") }
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(PureWhite)
                ) {
                    when (destination) {
                        StudioDestination.PROJECTS -> ProjectsDashboardScreen(
                            userFirstName = userFirstName,
                            userInitial = userInitial,
                            userPhotoUrl = userPhotoUrl,
                            projectsState = projectsState,
                            buildsState = buildsState,
                            searchQuery = searchQuery,
                            statusFilter = statusFilter,
                            iconVersion = iconVersion,
                            onSearchChange = viewModel::setSearchQuery,
                            onStatusFilterChange = viewModel::setStatusFilter,
                            onQuickStartUrl = { url -> viewModel.startNewProject(context, url) },
                            onStartBlueprint = { bp -> viewModel.startFromBlueprint(context, bp) },
                            onOpenProject = { project, tab -> viewModel.openProject(context, project, tab) },
                            onDuplicateProject = viewModel::duplicateProject,
                            onDeleteProject = viewModel::deleteProject,
                            onAvatarClick = { showAccountDialog = true }
                        )
                        StudioDestination.BUILDER -> BuilderScreen(
                            project = draftProject,
                            activeTab = builderTab,
                            hasUnsavedChanges = hasUnsavedChanges,
                            isSaving = isSaving,
                            isFetchingIcon = isFetchingIcon,
                            iconVersion = iconVersion,
                            onSelectTab = viewModel::selectBuilderTab,
                            onUpdateDraft = viewModel::updateDraft,
                            onSave = { viewModel.saveDraft(context) },
                            onEnsureSavedThen = { action -> viewModel.ensureSavedThen(context, action) },
                            onBuildRecorded = viewModel::recordBuildExport,
                            onFetchWebsiteIcon = { url, silent -> viewModel.fetchWebsiteIcon(context, url, silent) },
                            onCustomIconUpdated = viewModel::notifyCustomIconUpdated,
                            onShowMessage = viewModel::showMessage,
                            onNavigateBackToProjects = { viewModel.navigateTo(StudioDestination.PROJECTS) }
                        )
                        StudioDestination.BUILDS -> BuildsHistoryScreen(
                            buildsState = buildsState,
                            projects = (projectsState as? UiState.Success)?.data.orEmpty(),
                            onOpenProject = { project -> viewModel.openProject(context, project, BuilderTab.EXPORT) },
                            onDeleteBuild = viewModel::deleteBuildRecord
                        )
                    }
                }
            }
        }
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            containerColor = PureWhite,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Account", fontWeight = FontWeight.Bold, color = MatteBlack) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!currentUser.displayName.isNullOrBlank()) {
                        Text(
                            text = currentUser.displayName.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MatteBlack,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!currentUser.email.isNullOrBlank()) {
                        Text(
                            text = currentUser.email.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedGrayText
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAccountDialog = false
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = onSignedOut
                        )
                    },
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = MatteBlack,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign Out", color = MatteBlack, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountDialog = false }) {
                    Text("Close", color = MutedGrayText)
                }
            }
        )
    }
}

@Composable
private fun MinimalistBottomNavBar(
    currentDestination: StudioDestination,
    accountDialogOpen: Boolean,
    onSelectDestination: (StudioDestination) -> Unit,
    onOpenAccount: () -> Unit
) {
    Surface(
        color = PureWhite,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = SoftBorderGray.copy(alpha = 0.65f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(64.dp)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalistNavIcon(
                    selected = currentDestination == StudioDestination.PROJECTS && !accountDialogOpen,
                    activeIcon = Icons.Rounded.Home,
                    inactiveIcon = Icons.Outlined.Home,
                    contentDescription = "Projects",
                    testTag = "nav_projects",
                    onClick = { onSelectDestination(StudioDestination.PROJECTS) }
                )
                MinimalistNavIcon(
                    selected = currentDestination == StudioDestination.BUILDS && !accountDialogOpen,
                    activeIcon = Icons.Rounded.Schedule,
                    inactiveIcon = Icons.Outlined.Schedule,
                    contentDescription = "Build History",
                    testTag = "nav_builds",
                    onClick = { onSelectDestination(StudioDestination.BUILDS) }
                )
                MinimalistNavIcon(
                    selected = currentDestination == StudioDestination.BUILDER && !accountDialogOpen,
                    activeIcon = Icons.Rounded.Layers,
                    inactiveIcon = Icons.Outlined.Layers,
                    contentDescription = "Builder",
                    testTag = "nav_builder",
                    onClick = { onSelectDestination(StudioDestination.BUILDER) }
                )
                MinimalistNavIcon(
                    selected = accountDialogOpen,
                    activeIcon = Icons.Rounded.Person,
                    inactiveIcon = Icons.Outlined.Person,
                    contentDescription = "Account",
                    testTag = "nav_account",
                    onClick = onOpenAccount
                )
            }
        }
    }
}

@Composable
private fun MinimalistNavIcon(
    selected: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .size(width = 56.dp, height = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) activeIcon else inactiveIcon,
            contentDescription = contentDescription,
            tint = if (selected) MatteBlack else MutedGrayText,
            modifier = Modifier.size(25.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (selected) ActiveNavDotRed else PureWhite)
        )
    }
}

private fun destinationIcon(destination: StudioDestination, selected: Boolean) = when (destination) {
    StudioDestination.PROJECTS -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    StudioDestination.BUILDER -> if (selected) Icons.Rounded.Layers else Icons.Outlined.Layers
    StudioDestination.BUILDS -> if (selected) Icons.Rounded.Schedule else Icons.Outlined.Schedule
}
