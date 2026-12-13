package com.example.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class Web2ApkRepository(
    private val dao: Web2ApkDao
) {
    constructor(context: Context) : this(
        Web2ApkDatabase.getInstance(context).dao()
    )

    fun observeProjects(): Flow<List<WebAppProject>> =
        dao.observeProjects().map { list -> list.map { it.toDomain() } }

    fun observeBuilds(): Flow<List<BuildRecord>> =
        dao.observeBuilds().map { list -> list.map { it.toDomain() } }

    suspend fun createProject(project: WebAppProject): Result<String> {
        return try {
            val now = System.currentTimeMillis()
            val newId = UUID.randomUUID().toString()
            val sanitized = project.copy(
                id = newId,
                userId = "local",
                appName = project.appName.trim().take(30),
                packageName = project.packageName.trim().lowercase().take(100),
                websiteUrl = ProjectValidator.normalizeUrl(project.websiteUrl).take(500),
                versionName = project.versionName.trim().ifEmpty { "1.0.0" }.take(20),
                versionCode = project.versionCode.coerceIn(1L, 100000L),
                customUserAgent = project.customUserAgent.trim().take(300),
                splashDurationMs = project.splashDurationMs.coerceIn(500L, 5000L),
                bottomNavEntries = project.bottomNavEntries.take(4).map { it.take(120) },
                customCss = project.customCss.take(4000),
                customJs = project.customJs.take(4000),
                buildCount = 0L
            )
            val errors = ProjectValidator.validate(sanitized)
            require(errors.isEmpty()) { errors.first() }

            dao.upsertProject(
                ProjectEntity.fromDomain(
                    project = sanitized,
                    id = newId,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: WebAppProject): Result<Unit> {
        return try {
            require(project.id.isNotBlank()) { "Project ID must not be blank for update." }
            val now = System.currentTimeMillis()
            val existing = dao.getProjectById(project.id)
            val sanitized = project.copy(
                userId = "local",
                appName = project.appName.trim().take(30),
                packageName = project.packageName.trim().lowercase().take(100),
                websiteUrl = ProjectValidator.normalizeUrl(project.websiteUrl).take(500),
                versionName = project.versionName.trim().ifEmpty { "1.0.0" }.take(20),
                versionCode = project.versionCode.coerceIn(1L, 100000L),
                customUserAgent = project.customUserAgent.trim().take(300),
                splashDurationMs = project.splashDurationMs.coerceIn(500L, 5000L),
                bottomNavEntries = project.bottomNavEntries.take(4).map { it.take(120) },
                customCss = project.customCss.take(4000),
                customJs = project.customJs.take(4000),
                buildCount = existing?.buildCount ?: project.buildCount
            )
            val errors = ProjectValidator.validate(sanitized)
            require(errors.isEmpty()) { errors.first() }

            dao.upsertProject(
                ProjectEntity.fromDomain(
                    project = sanitized,
                    id = project.id,
                    createdAtMs = existing?.createdAtMs ?: project.createdAt ?: now,
                    updatedAtMs = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordBuildExport(
        project: WebAppProject,
        artifactName: String,
        exportTarget: ExportTarget,
        fileCount: Int,
        archiveSizeBytes: Long
    ): Result<String> {
        return try {
            require(project.id.isNotBlank()) { "Save project before recording build export." }
            val now = System.currentTimeMillis()
            val buildId = UUID.randomUUID().toString()
            val entity = BuildRecordEntity(
                id = buildId,
                userId = "local",
                projectId = project.id,
                appName = project.appName.trim().take(30),
                packageName = project.packageName.trim().lowercase().take(100),
                versionName = project.versionName.trim().ifEmpty { "1.0.0" }.take(20),
                versionCode = project.versionCode.coerceIn(1L, 100000L),
                artifactName = artifactName.trim().take(120),
                exportTarget = exportTarget.wire,
                fileCount = fileCount.coerceIn(1, 500).toLong(),
                archiveSizeBytes = archiveSizeBytes.coerceIn(1L, 50_000_000L),
                status = "COMPLETED",
                createdAtMs = now
            )
            dao.insertBuild(entity)
            dao.incrementBuildCount(
                projectId = project.id,
                status = ProjectStatus.READY.wire,
                updatedAtMs = now
            )
            Result.success(buildId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        return try {
            require(projectId.isNotBlank()) { "Project ID must not be blank." }
            dao.deleteProject(projectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteBuild(buildId: String): Result<Unit> {
        return try {
            require(buildId.isNotBlank()) { "Build ID must not be blank." }
            dao.deleteBuild(buildId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
