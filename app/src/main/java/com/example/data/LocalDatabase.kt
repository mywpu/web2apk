package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

private const val NAV_DELIMITER = "\u001F"

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val userId: String = "local",
    val appName: String,
    val packageName: String,
    val websiteUrl: String,
    val versionName: String,
    val versionCode: Long,
    val status: String,
    val primaryColorHex: String,
    val splashColorHex: String,
    val iconBgHex: String,
    val iconGlyph: String,
    val orientation: String,
    val statusBarStyle: String,
    val externalLinkMode: String,
    val userAgentMode: String,
    val customUserAgent: String,
    val splashDurationMs: Long,
    val javascriptEnabled: Boolean,
    val domStorageEnabled: Boolean,
    val pullToRefreshEnabled: Boolean,
    val zoomControlsEnabled: Boolean,
    val fullscreenMode: Boolean,
    val splashScreenEnabled: Boolean,
    val showTopBar: Boolean,
    val showBottomNav: Boolean,
    val bottomNavEntriesJoined: String,
    val permCamera: Boolean,
    val permLocation: Boolean,
    val permMicrophone: Boolean,
    val permFileUpload: Boolean,
    val bgPushEnabled: Boolean = false,
    val bgPushEndpointUrl: String = "",
    val bgPushAuthHeader: String = "",
    val bgPushIntervalMinutes: Long = 15L,
    val groupedSitesEnabled: Boolean = false,
    val groupedSitesJoined: String = "",
    val allowedDomains: String = "",
    val customCss: String,
    val customJs: String,
    val buildCount: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    fun toDomain(): WebAppProject = WebAppProject(
        id = id,
        userId = userId,
        appName = appName,
        packageName = packageName,
        websiteUrl = websiteUrl,
        versionName = versionName,
        versionCode = versionCode,
        status = status,
        primaryColorHex = primaryColorHex,
        splashColorHex = splashColorHex,
        iconBgHex = iconBgHex,
        iconGlyph = iconGlyph,
        orientation = orientation,
        statusBarStyle = statusBarStyle,
        externalLinkMode = externalLinkMode,
        userAgentMode = userAgentMode,
        customUserAgent = customUserAgent,
        splashDurationMs = splashDurationMs,
        javascriptEnabled = javascriptEnabled,
        domStorageEnabled = domStorageEnabled,
        pullToRefreshEnabled = pullToRefreshEnabled,
        zoomControlsEnabled = zoomControlsEnabled,
        fullscreenMode = fullscreenMode,
        splashScreenEnabled = splashScreenEnabled,
        showTopBar = showTopBar,
        showBottomNav = showBottomNav,
        bottomNavEntries = if (bottomNavEntriesJoined.isEmpty()) {
            emptyList()
        } else {
            bottomNavEntriesJoined.split(NAV_DELIMITER)
        },
        permCamera = permCamera,
        permLocation = permLocation,
        permMicrophone = permMicrophone,
        permFileUpload = permFileUpload,
        bgPushEnabled = bgPushEnabled,
        bgPushEndpointUrl = bgPushEndpointUrl,
        bgPushAuthHeader = bgPushAuthHeader,
        bgPushIntervalMinutes = bgPushIntervalMinutes,
        groupedSitesEnabled = groupedSitesEnabled,
        groupedSites = if (groupedSitesJoined.isEmpty()) {
            emptyList()
        } else {
            groupedSitesJoined.split(NAV_DELIMITER)
        },
        allowedDomains = allowedDomains,
        customCss = customCss,
        customJs = customJs,
        buildCount = buildCount,
        createdAt = createdAtMs,
        updatedAt = updatedAtMs
    )

    companion object {
        fun fromDomain(
            project: WebAppProject,
            id: String,
            createdAtMs: Long,
            updatedAtMs: Long
        ): ProjectEntity = ProjectEntity(
            id = id,
            userId = "local",
            appName = project.appName,
            packageName = project.packageName,
            websiteUrl = project.websiteUrl,
            versionName = project.versionName,
            versionCode = project.versionCode,
            status = ProjectStatus.fromWire(project.status).wire,
            primaryColorHex = project.primaryColorHex,
            splashColorHex = project.splashColorHex,
            iconBgHex = project.iconBgHex,
            iconGlyph = IconGlyph.fromWire(project.iconGlyph).wire,
            orientation = AppOrientation.fromWire(project.orientation).wire,
            statusBarStyle = StatusBarStyle.fromWire(project.statusBarStyle).wire,
            externalLinkMode = ExternalLinkMode.fromWire(project.externalLinkMode).wire,
            userAgentMode = UserAgentMode.fromWire(project.userAgentMode).wire,
            customUserAgent = project.customUserAgent,
            splashDurationMs = project.splashDurationMs,
            javascriptEnabled = project.javascriptEnabled,
            domStorageEnabled = project.domStorageEnabled,
            pullToRefreshEnabled = project.pullToRefreshEnabled,
            zoomControlsEnabled = project.zoomControlsEnabled,
            fullscreenMode = project.fullscreenMode,
            splashScreenEnabled = project.splashScreenEnabled,
            showTopBar = project.showTopBar,
            showBottomNav = project.showBottomNav,
            bottomNavEntriesJoined = project.bottomNavEntries
                .take(4)
                .joinToString(NAV_DELIMITER) { it.replace(NAV_DELIMITER, "").take(120) },
            permCamera = project.permCamera,
            permLocation = project.permLocation,
            permMicrophone = project.permMicrophone,
            permFileUpload = project.permFileUpload,
            bgPushEnabled = project.bgPushEnabled,
            bgPushEndpointUrl = project.bgPushEndpointUrl.trim().take(500),
            bgPushAuthHeader = project.bgPushAuthHeader.trim().take(300),
            bgPushIntervalMinutes = project.bgPushIntervalMinutes.coerceIn(15L, 720L),
            groupedSitesEnabled = project.groupedSitesEnabled,
            groupedSitesJoined = project.groupedSites
                .take(12)
                .joinToString(NAV_DELIMITER) { it.replace(NAV_DELIMITER, "").take(600) },
            allowedDomains = project.allowedDomains.trim().take(1000),
            customCss = project.customCss,
            customJs = project.customJs,
            buildCount = project.buildCount,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs
        )
    }
}

@Entity(tableName = "builds")
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val userId: String = "local",
    val projectId: String,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val artifactName: String,
    val exportTarget: String,
    val fileCount: Long,
    val archiveSizeBytes: Long,
    val status: String,
    val createdAtMs: Long
) {
    fun toDomain(): BuildRecord = BuildRecord(
        id = id,
        userId = userId,
        projectId = projectId,
        appName = appName,
        packageName = packageName,
        versionName = versionName,
        versionCode = versionCode,
        artifactName = artifactName,
        exportTarget = exportTarget,
        fileCount = fileCount,
        archiveSizeBytes = archiveSizeBytes,
        status = status,
        createdAt = createdAtMs
    )
}

@Dao
interface Web2ApkDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC, createdAtMs DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("UPDATE projects SET buildCount = buildCount + 1, status = :status, updatedAtMs = :updatedAtMs WHERE id = :projectId")
    suspend fun incrementBuildCount(projectId: String, status: String, updatedAtMs: Long)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)

    @Query("SELECT * FROM builds ORDER BY createdAtMs DESC")
    fun observeBuilds(): Flow<List<BuildRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBuild(entity: BuildRecordEntity)

    @Query("DELETE FROM builds WHERE id = :buildId")
    suspend fun deleteBuild(buildId: String)
}

@Database(
    entities = [ProjectEntity::class, BuildRecordEntity::class],
    version = 3,
    exportSchema = false
)
abstract class Web2ApkDatabase : RoomDatabase() {
    abstract fun dao(): Web2ApkDao

    companion object {
        @Volatile
        private var INSTANCE: Web2ApkDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN bgPushEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projects ADD COLUMN bgPushEndpointUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE projects ADD COLUMN bgPushAuthHeader TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE projects ADD COLUMN bgPushIntervalMinutes INTEGER NOT NULL DEFAULT 15")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE projects ADD COLUMN groupedSitesEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projects ADD COLUMN groupedSitesJoined TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE projects ADD COLUMN allowedDomains TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): Web2ApkDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    Web2ApkDatabase::class.java,
                    "web2apk_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
