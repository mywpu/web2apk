package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BuildRecord
import com.example.data.ExportTarget
import com.example.data.GroupedSite
import com.example.data.ProjectStatus
import com.example.data.ProjectValidator
import com.example.data.StarterBlueprint
import com.example.data.Web2ApkRepository
import com.example.data.WebAppProject
import com.example.generator.WebsiteIconFetcher
import com.example.BuildConfig
import com.example.ui.components.ProjectIconStorage
import com.example.update.ReleaseInfo
import com.example.update.UpdateCheckResult
import com.example.update.UpdateChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StudioDestination(val route: String, val label: String) {
    PROJECTS("projects", "Projects"),
    BUILDER("builder", "Builder"),
    BUILDS("builds", "Builds")
}

enum class BuilderTab(val label: String) {
    SETUP("Overview"),
    DESIGN("Design"),
    ENGINE("WebView"),
    PREVIEW("Preview"),
    EXPORT("APK")
}

class Web2ApkViewModel(
    private val repository: Web2ApkRepository
) : ViewModel() {

    private val currentUserId: String = "local"

    val projectsState: StateFlow<UiState<List<WebAppProject>>> = repository.observeProjects()
        .map<List<WebAppProject>, UiState<List<WebAppProject>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing projects", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load projects"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val buildsState: StateFlow<UiState<List<BuildRecord>>> = repository.observeBuilds()
        .map<List<BuildRecord>, UiState<List<BuildRecord>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing builds", error)
            emit(UiState.Error(error.localizedMessage ?: "Failed to load build history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val _currentDestination = MutableStateFlow(StudioDestination.PROJECTS)
    val currentDestination: StateFlow<StudioDestination> = _currentDestination.asStateFlow()

    private val _builderTab = MutableStateFlow(BuilderTab.SETUP)
    val builderTab: StateFlow<BuilderTab> = _builderTab.asStateFlow()

    private val _draftProject = MutableStateFlow(newDefaultProject())
    val draftProject: StateFlow<WebAppProject> = _draftProject.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _isFetchingIcon = MutableStateFlow(false)
    val isFetchingIcon: StateFlow<Boolean> = _isFetchingIcon.asStateFlow()

    private val _isFetchingSiteIcons = MutableStateFlow(false)
    val isFetchingSiteIcons: StateFlow<Boolean> = _isFetchingSiteIcons.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow<String?>(null)
    val statusFilter: StateFlow<String?> = _statusFilter.asStateFlow()

    private val _iconVersion = MutableStateFlow(0)
    val iconVersion: StateFlow<Int> = _iconVersion.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    private val _availableUpdate = MutableStateFlow<ReleaseInfo?>(null)
    val availableUpdate: StateFlow<ReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateStatusLabel = MutableStateFlow<String?>(null)
    val updateStatusLabel: StateFlow<String?> = _updateStatusLabel.asStateFlow()

    private var iconFetchJob: Job? = null

    init {
        checkForAppUpdates(manual = false)
    }

    fun checkForAppUpdates(manual: Boolean) {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            if (manual) {
                _updateStatusLabel.value = "Checking GitHub Releases..."
            }
            when (val result = UpdateChecker.checkForUpdates(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _availableUpdate.value = result.release
                    _updateStatusLabel.value = "Update available: ${result.release.tagName}"
                }
                is UpdateCheckResult.UpToDate -> {
                    _availableUpdate.value = null
                    _updateStatusLabel.value = "Up to date (${result.latestTag})"
                    if (manual) {
                        _snackbarMessages.tryEmit("Already on the latest version (${result.latestTag})")
                    }
                }
                is UpdateCheckResult.Error -> {
                    _updateStatusLabel.value = if (manual) result.message else null
                    if (manual) {
                        _snackbarMessages.tryEmit("Update check failed: ${result.message}")
                    }
                }
            }
            _isCheckingUpdate.value = false
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    private fun newDefaultProject(): WebAppProject = WebAppProject(
        userId = currentUserId,
        appName = "My Web App",
        packageName = "com.studio.mywebapp",
        websiteUrl = "https://example.com",
        status = ProjectStatus.DRAFT.wire
    )

    fun navigateTo(destination: StudioDestination) {
        _currentDestination.value = destination
    }

    fun selectBuilderTab(tab: BuilderTab) {
        _builderTab.value = tab
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setStatusFilter(status: String?) {
        _statusFilter.value = status
    }

    fun notifyCustomIconUpdated() {
        _iconVersion.value = _iconVersion.value + 1
    }

    fun fetchWebsiteIcon(
        context: Context,
        url: String = _draftProject.value.websiteUrl,
        silent: Boolean = false
    ) {
        val projectKey = _draftProject.value.id.ifBlank { "draft_current" }
        val appContext = context.applicationContext
        iconFetchJob?.cancel()
        iconFetchJob = viewModelScope.launch {
            _isFetchingIcon.value = true
            val result = WebsiteIconFetcher.fetchAndSaveIcon(appContext, url, projectKey)
            _isFetchingIcon.value = false
            if (result.success) {
                _iconVersion.value = _iconVersion.value + 1
                if (!silent) {
                    _snackbarMessages.tryEmit("Website icon applied (${result.width}x${result.height})")
                }
            } else if (!silent) {
                _snackbarMessages.tryEmit(result.error ?: "Could not fetch website icon")
            }
        }
    }

    fun fetchGroupedSiteIcon(
        context: Context,
        siteUrl: String,
        siteKey: String,
        silent: Boolean = true
    ) {
        val projectKey = _draftProject.value.id.ifBlank { "draft_current" }
        val appContext = context.applicationContext
        viewModelScope.launch {
            val result = WebsiteIconFetcher.fetchAndSaveSiteIcon(appContext, siteUrl, projectKey, siteKey)
            if (result.success) {
                _iconVersion.value = _iconVersion.value + 1
                if (!silent) {
                    _snackbarMessages.tryEmit("Site icon fetched (${result.width}x${result.height})")
                }
            } else if (!silent) {
                _snackbarMessages.tryEmit(result.error ?: "Could not fetch site icon")
            }
        }
    }

    fun fetchAllGroupedSiteIcons(context: Context) {
        val project = _draftProject.value
        val sites = project.groupedSites.take(12).mapIndexed { idx, wire -> GroupedSite.fromWire(wire, idx) }
        if (sites.isEmpty()) {
            _snackbarMessages.tryEmit("Add grouped sites first")
            return
        }
        val projectKey = project.id.ifBlank { "draft_current" }
        val appContext = context.applicationContext
        viewModelScope.launch {
            _isFetchingSiteIcons.value = true
            var okCount = 0
            for ((idx, site) in sites.withIndex()) {
                val res = WebsiteIconFetcher.fetchAndSaveSiteIcon(
                    context = appContext,
                    rawUrl = site.url,
                    projectKey = projectKey,
                    siteKey = site.effectiveIconKey(idx)
                )
                if (res.success) okCount++
            }
            _iconVersion.value = _iconVersion.value + 1
            _isFetchingSiteIcons.value = false
            _snackbarMessages.tryEmit("Fetched $okCount/${sites.size} site icons")
        }
    }

    fun createBundleCollageLauncherIcon(context: Context) {
        val project = _draftProject.value
        val projectKey = project.id.ifBlank { "draft_current" }
        val keys = project.groupedSites.take(4).mapIndexed { idx, wire ->
            GroupedSite.fromWire(wire, idx).effectiveIconKey(idx)
        }
        val created = ProjectIconStorage.createBundleCollageIcon(
            context = context.applicationContext,
            projectKey = projectKey,
            siteKeys = keys,
            bgHex = project.iconBgHex
        )
        if (created) {
            _iconVersion.value = _iconVersion.value + 1
            _snackbarMessages.tryEmit("Created 2x2 bundle launcher icon")
        } else {
            _snackbarMessages.tryEmit("Fetch grouped site icons first")
        }
    }

    fun startNewProject(context: Context, initialUrl: String = "") {
        ProjectIconStorage.clearDraftIcon(context.applicationContext)
        _iconVersion.value = _iconVersion.value + 1

        val normalized = if (initialUrl.isNotBlank()) ProjectValidator.normalizeUrl(initialUrl) else "https://example.com"
        val inferredName = inferAppNameFromUrl(normalized).ifEmpty { "My Web App" }
        val inferredPkg = ProjectValidator.generatePackageName(inferredName, normalized)
        _draftProject.value = WebAppProject(
            userId = currentUserId,
            appName = inferredName,
            packageName = inferredPkg,
            websiteUrl = normalized,
            status = ProjectStatus.DRAFT.wire
        )
        _hasUnsavedChanges.value = true
        _builderTab.value = BuilderTab.SETUP
        _currentDestination.value = StudioDestination.BUILDER

        if (initialUrl.isNotBlank()) {
            fetchWebsiteIcon(context, normalized, silent = false)
        }
    }

    fun startFromBlueprint(context: Context, blueprint: StarterBlueprint) {
        ProjectIconStorage.clearDraftIcon(context.applicationContext)
        _iconVersion.value = _iconVersion.value + 1

        val pkg = ProjectValidator.generatePackageName(blueprint.defaultAppName, blueprint.defaultUrl)
        _draftProject.value = WebAppProject(
            userId = currentUserId,
            appName = blueprint.defaultAppName,
            packageName = pkg,
            websiteUrl = blueprint.defaultUrl,
            primaryColorHex = blueprint.primaryColorHex,
            splashColorHex = "#013B74",
            iconBgHex = blueprint.iconBgHex,
            iconGlyph = blueprint.iconGlyph.wire,
            showTopBar = blueprint.showTopBar,
            showBottomNav = blueprint.showBottomNav,
            fullscreenMode = blueprint.fullscreenMode,
            pullToRefreshEnabled = blueprint.pullToRefreshEnabled,
            bottomNavEntries = blueprint.bottomNavEntries,
            groupedSitesEnabled = blueprint.groupedSitesEnabled,
            groupedSites = blueprint.groupedSites,
            status = ProjectStatus.DRAFT.wire
        )
        _hasUnsavedChanges.value = true
        _builderTab.value = BuilderTab.SETUP
        _currentDestination.value = StudioDestination.BUILDER

        if (blueprint.groupedSitesEnabled && blueprint.groupedSites.isNotEmpty()) {
            fetchAllGroupedSiteIcons(context)
        }
        if (!blueprint.defaultUrl.contains("example.com", ignoreCase = true)) {
            fetchWebsiteIcon(context, blueprint.defaultUrl, silent = true)
        }
    }

    fun openProject(context: Context, project: WebAppProject, initialTab: BuilderTab = BuilderTab.SETUP) {
        _draftProject.value = project
        _hasUnsavedChanges.value = false
        _builderTab.value = initialTab
        _currentDestination.value = StudioDestination.BUILDER

        // Auto-fetch website icon if this project does not yet have a local cached icon
        val existingIcon = ProjectIconStorage.iconFile(context.applicationContext, project.id)
        if (!existingIcon.exists() && project.websiteUrl.isNotBlank() &&
            !project.websiteUrl.contains("example.com", ignoreCase = true)
        ) {
            fetchWebsiteIcon(context, project.websiteUrl, silent = true)
        }
    }

    fun updateDraft(transform: (WebAppProject) -> WebAppProject) {
        _draftProject.value = transform(_draftProject.value)
        _hasUnsavedChanges.value = true
    }

    fun saveDraft(context: Context, onSaved: ((WebAppProject) -> Unit)? = null) {
        val current = _draftProject.value
        val normalized = current.copy(
            websiteUrl = ProjectValidator.normalizeUrl(current.websiteUrl),
            appName = current.appName.trim(),
            packageName = current.packageName.trim().lowercase()
        )
        val errors = ProjectValidator.validate(normalized)
        if (errors.isNotEmpty()) {
            _snackbarMessages.tryEmit(errors.first())
            return
        }

        val appContext = context.applicationContext
        viewModelScope.launch {
            _isSaving.value = true
            if (normalized.id.isBlank()) {
                val result = repository.createProject(normalized)
                _isSaving.value = false
                result.onSuccess { newId ->
                    ProjectIconStorage.migrateDraftIcon(appContext, newId)
                    val saved = normalized.copy(id = newId, userId = currentUserId)
                    _draftProject.value = saved
                    _hasUnsavedChanges.value = false
                    _iconVersion.value = _iconVersion.value + 1
                    _snackbarMessages.tryEmit("Project saved")
                    onSaved?.invoke(saved)
                }.onFailure { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to create project")
                }
            } else {
                val result = repository.updateProject(normalized)
                _isSaving.value = false
                result.onSuccess {
                    _draftProject.value = normalized
                    _hasUnsavedChanges.value = false
                    _snackbarMessages.tryEmit("Changes saved")
                    onSaved?.invoke(normalized)
                }.onFailure { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to update project")
                }
            }
        }
    }

    fun ensureSavedThen(context: Context, action: (WebAppProject) -> Unit) {
        val current = _draftProject.value
        if (current.id.isBlank() || _hasUnsavedChanges.value) {
            saveDraft(context, onSaved = action)
        } else {
            action(current)
        }
    }

    fun duplicateProject(project: WebAppProject) {
        val copyName = ("${project.appName.take(24)} Copy").trim().take(30)
        val copyPkg = ProjectValidator.generatePackageName(copyName, project.websiteUrl)
        val duplicated = project.copy(
            id = "",
            appName = copyName,
            packageName = copyPkg,
            status = ProjectStatus.DRAFT.wire,
            buildCount = 0L,
            createdAt = null,
            updatedAt = null
        )
        viewModelScope.launch {
            repository.createProject(duplicated).onSuccess {
                _snackbarMessages.tryEmit("Duplicated \"${project.appName}\"")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not duplicate project")
            }
        }
    }

    fun deleteProject(project: WebAppProject) {
        if (project.id.isBlank()) return
        viewModelScope.launch {
            repository.deleteProject(project.id).onSuccess {
                if (_draftProject.value.id == project.id) {
                    _draftProject.value = newDefaultProject()
                    _hasUnsavedChanges.value = false
                    if (_currentDestination.value == StudioDestination.BUILDER) {
                        _currentDestination.value = StudioDestination.PROJECTS
                    }
                }
                _snackbarMessages.tryEmit("Deleted \"${project.appName}\"")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to delete project")
            }
        }
    }

    fun recordBuildExport(
        project: WebAppProject,
        artifactName: String,
        exportTarget: ExportTarget,
        fileCount: Int,
        archiveSizeBytes: Long
    ) {
        viewModelScope.launch {
            repository.recordBuildExport(
                project = project,
                artifactName = artifactName,
                exportTarget = exportTarget,
                fileCount = fileCount,
                archiveSizeBytes = archiveSizeBytes
            ).onSuccess {
                if (_draftProject.value.id == project.id) {
                    _draftProject.value = _draftProject.value.copy(
                        buildCount = _draftProject.value.buildCount + 1L,
                        status = ProjectStatus.READY.wire
                    )
                }
                _snackbarMessages.tryEmit("Built & exported $artifactName")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "APK exported (could not save build log)")
            }
        }
    }

    fun deleteBuildRecord(record: BuildRecord) {
        if (record.id.isBlank()) return
        viewModelScope.launch {
            repository.deleteBuild(record.id).onSuccess {
                _snackbarMessages.tryEmit("Removed build log")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to remove build log")
            }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessages.tryEmit(msg)
    }

    private fun inferAppNameFromUrl(url: String): String {
        return runCatching {
            val host = java.net.URI(url).host.orEmpty().removePrefix("www.")
            val main = host.substringBefore('.').replace(Regex("[^a-zA-Z0-9]"), " ").trim()
            main.replaceFirstChar { it.uppercase() }.take(30)
        }.getOrDefault("")
    }

    private companion object {
        const val TAG = "Web2ApkVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
