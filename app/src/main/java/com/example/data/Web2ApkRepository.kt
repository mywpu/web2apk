package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class Web2ApkRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        require(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    fun observeProjects(userId: String): Flow<List<WebAppProject>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WebAppProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBuilds(userId: String): Flow<List<BuildRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/builds"
        emitAll(
            db.collection("users").document(userId).collection("builds")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BuildRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: WebAppProject): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val sanitized = project.copy(
                userId = uid,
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

            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "appName" to sanitized.appName,
                "packageName" to sanitized.packageName,
                "websiteUrl" to sanitized.websiteUrl,
                "versionName" to sanitized.versionName,
                "versionCode" to sanitized.versionCode,
                "status" to ProjectStatus.fromWire(sanitized.status).wire,
                "primaryColorHex" to sanitized.primaryColorHex,
                "splashColorHex" to sanitized.splashColorHex,
                "iconBgHex" to sanitized.iconBgHex,
                "iconGlyph" to IconGlyph.fromWire(sanitized.iconGlyph).wire,
                "orientation" to AppOrientation.fromWire(sanitized.orientation).wire,
                "statusBarStyle" to StatusBarStyle.fromWire(sanitized.statusBarStyle).wire,
                "externalLinkMode" to ExternalLinkMode.fromWire(sanitized.externalLinkMode).wire,
                "userAgentMode" to UserAgentMode.fromWire(sanitized.userAgentMode).wire,
                "customUserAgent" to sanitized.customUserAgent,
                "splashDurationMs" to sanitized.splashDurationMs,
                "javascriptEnabled" to sanitized.javascriptEnabled,
                "domStorageEnabled" to sanitized.domStorageEnabled,
                "pullToRefreshEnabled" to sanitized.pullToRefreshEnabled,
                "zoomControlsEnabled" to sanitized.zoomControlsEnabled,
                "fullscreenMode" to sanitized.fullscreenMode,
                "splashScreenEnabled" to sanitized.splashScreenEnabled,
                "showTopBar" to sanitized.showTopBar,
                "showBottomNav" to sanitized.showBottomNav,
                "bottomNavEntries" to sanitized.bottomNavEntries,
                "permCamera" to sanitized.permCamera,
                "permLocation" to sanitized.permLocation,
                "permMicrophone" to sanitized.permMicrophone,
                "permFileUpload" to sanitized.permFileUpload,
                "customCss" to sanitized.customCss,
                "customJs" to sanitized.customJs,
                "buildCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: WebAppProject): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Project ID must not be blank for update." }
            val sanitized = project.copy(
                userId = uid,
                appName = project.appName.trim().take(30),
                packageName = project.packageName.trim().lowercase().take(100),
                websiteUrl = ProjectValidator.normalizeUrl(project.websiteUrl).take(500),
                versionName = project.versionName.trim().ifEmpty { "1.0.0" }.take(20),
                versionCode = project.versionCode.coerceIn(1L, 100000L),
                customUserAgent = project.customUserAgent.trim().take(300),
                splashDurationMs = project.splashDurationMs.coerceIn(500L, 5000L),
                bottomNavEntries = project.bottomNavEntries.take(4).map { it.take(120) },
                customCss = project.customCss.take(4000),
                customJs = project.customJs.take(4000)
            )
            val errors = ProjectValidator.validate(sanitized)
            require(errors.isEmpty()) { errors.first() }

            val docRef = db.collection("users").document(uid).collection("projects").document(project.id)
            docPath = docRef.path

            val updates = mapOf(
                "appName" to sanitized.appName,
                "packageName" to sanitized.packageName,
                "websiteUrl" to sanitized.websiteUrl,
                "versionName" to sanitized.versionName,
                "versionCode" to sanitized.versionCode,
                "status" to ProjectStatus.fromWire(sanitized.status).wire,
                "primaryColorHex" to sanitized.primaryColorHex,
                "splashColorHex" to sanitized.splashColorHex,
                "iconBgHex" to sanitized.iconBgHex,
                "iconGlyph" to IconGlyph.fromWire(sanitized.iconGlyph).wire,
                "orientation" to AppOrientation.fromWire(sanitized.orientation).wire,
                "statusBarStyle" to StatusBarStyle.fromWire(sanitized.statusBarStyle).wire,
                "externalLinkMode" to ExternalLinkMode.fromWire(sanitized.externalLinkMode).wire,
                "userAgentMode" to UserAgentMode.fromWire(sanitized.userAgentMode).wire,
                "customUserAgent" to sanitized.customUserAgent,
                "splashDurationMs" to sanitized.splashDurationMs,
                "javascriptEnabled" to sanitized.javascriptEnabled,
                "domStorageEnabled" to sanitized.domStorageEnabled,
                "pullToRefreshEnabled" to sanitized.pullToRefreshEnabled,
                "zoomControlsEnabled" to sanitized.zoomControlsEnabled,
                "fullscreenMode" to sanitized.fullscreenMode,
                "splashScreenEnabled" to sanitized.splashScreenEnabled,
                "showTopBar" to sanitized.showTopBar,
                "showBottomNav" to sanitized.showBottomNav,
                "bottomNavEntries" to sanitized.bottomNavEntries,
                "permCamera" to sanitized.permCamera,
                "permLocation" to sanitized.permLocation,
                "permMicrophone" to sanitized.permMicrophone,
                "permFileUpload" to sanitized.permFileUpload,
                "customCss" to sanitized.customCss,
                "customJs" to sanitized.customJs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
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
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/builds"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Save project before recording build export." }
            val buildRef = db.collection("users").document(uid).collection("builds").document()
            val projRef = db.collection("users").document(uid).collection("projects").document(project.id)
            docPath = buildRef.path

            val buildPayload = mapOf(
                "userId" to uid,
                "projectId" to project.id,
                "appName" to project.appName.trim().take(30),
                "packageName" to project.packageName.trim().lowercase().take(100),
                "versionName" to project.versionName.trim().ifEmpty { "1.0.0" }.take(20),
                "versionCode" to project.versionCode.coerceIn(1L, 100000L),
                "artifactName" to artifactName.trim().take(120),
                "exportTarget" to exportTarget.wire,
                "fileCount" to fileCount.coerceIn(1, 500).toLong(),
                "archiveSizeBytes" to archiveSizeBytes.coerceIn(1L, 50_000_000L),
                "status" to "COMPLETED",
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(buildRef, buildPayload)
            batch.update(
                projRef,
                mapOf(
                    "buildCount" to FieldValue.increment(1L),
                    "status" to ProjectStatus.READY.wire,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(buildRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBuild(buildId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/builds/$buildId"
        return try {
            val uid = requireUserId()
            require(buildId.isNotBlank()) { "Build ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("builds").document(buildId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
