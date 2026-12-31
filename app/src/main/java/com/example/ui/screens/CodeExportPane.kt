package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.ExportTarget
import com.example.data.WebAppProject
import com.example.generator.AabBuilder
import com.example.generator.AndroidProjectGenerator
import com.example.generator.ApkBuilder
import com.example.ui.components.AppIconBadge
import com.example.ui.components.GroupedSettingsCard
import com.example.ui.components.ProjectIconStorage
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatFileSize
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberDraft
import com.example.ui.theme.CodeAccent
import com.example.ui.theme.CodeBg
import com.example.ui.theme.CodeBorder
import com.example.ui.theme.CodeMuted
import com.example.ui.theme.CodeSurface
import com.example.ui.theme.CodeText
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import com.example.ui.theme.SoftPillGray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val AAB_MIME_TYPE = "application/octet-stream"

@Composable
fun CodeExportPane(
    project: WebAppProject,
    iconVersion: Int,
    onEnsureSavedThen: ((WebAppProject) -> Unit) -> Unit,
    onBuildRecorded: (WebAppProject, String, ExportTarget, Int, Long) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val projectKey = project.id.ifBlank { "draft_current" }
    val customIconFile = remember(projectKey, iconVersion) {
        val f = ProjectIconStorage.iconFile(context, projectKey)
        if (f.exists() && f.length() > 0L) f else null
    }
    val preflightChecks = remember(project) { AndroidProjectGenerator.runPreflightChecks(project) }
    val generatedFiles = remember(project, customIconFile) {
        AndroidProjectGenerator.generateFiles(project, customIconFile != null)
    }
    val hasBlockingErrors = remember(preflightChecks) {
        preflightChecks.any { !it.passed && !it.isWarningOnly }
    }

    var selectedFileIndex by remember { mutableIntStateOf(7.coerceAtMost(generatedFiles.lastIndex)) }
    var isBuildingApk by remember { mutableStateOf(false) }
    var isBuildingAab by remember { mutableStateOf(false) }
    var pendingSaveProject by remember { mutableStateOf<WebAppProject?>(null) }
    var pendingSaveAabProject by remember { mutableStateOf<WebAppProject?>(null) }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(APK_MIME_TYPE)
    ) { uri ->
        val savedProj = pendingSaveProject ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBuildingApk = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ApkBuilder.buildSignedApk(context, savedProj, out)
                    } ?: error("Could not open destination file for writing.")
                }
            }
            isBuildingApk = false
            result.onSuccess { (entryCount, bytes) ->
                val artifactName = ApkBuilder.apkFileName(savedProj)
                onBuildRecorded(savedProj, artifactName, ExportTarget.SAVED_ZIP, entryCount, bytes)
            }.onFailure { err ->
                onShowMessage(err.localizedMessage ?: "Failed to build signed APK.")
            }
        }
    }

    val saveAabLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(AAB_MIME_TYPE)
    ) { uri ->
        val savedProj = pendingSaveAabProject ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isBuildingAab = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        AabBuilder.buildSignedAab(context, savedProj, out)
                    } ?: error("Could not open destination file for writing.")
                }
            }
            isBuildingAab = false
            result.onSuccess { (entryCount, bytes) ->
                val artifactName = AabBuilder.aabFileName(savedProj)
                onBuildRecorded(savedProj, artifactName, ExportTarget.SAVED_AAB, entryCount, bytes)
            }.onFailure { err ->
                onShowMessage(err.localizedMessage ?: "Failed to build signed AAB.")
            }
        }
    }

    val activeFile = generatedFiles.getOrElse(selectedFileIndex) { generatedFiles.first() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Signed APK Builder Card
        item(key = "apk_build_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.signedAndroidApk)
                GroupedSettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                appName = project.appName,
                                iconBgHex = project.iconBgHex,
                                iconGlyphWire = project.iconGlyph,
                                projectKey = projectKey,
                                iconVersion = iconVersion,
                                size = 48.dp,
                                shape = RoundedCornerShape(14.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ApkBuilder.apkFileName(project),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MatteBlack
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "APK Sig v1 + v2 · 4-byte aligned · API 24–35",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGrayText
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Surface(
                            color = SoftPillGray,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = EmeraldReady,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (customIconFile != null) {
                                        s.websiteIconEmbedded
                                    } else {
                                        s.monogramIconHint
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MatteBlack
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onEnsureSavedThen { saved ->
                                        pendingSaveProject = saved
                                        saveApkLauncher.launch(ApkBuilder.apkFileName(saved))
                                    }
                                },
                                enabled = !isBuildingApk && !hasBlockingErrors,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("save_apk_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MatteBlack,
                                    contentColor = PureWhite
                                )
                            ) {
                                if (isBuildingApk) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = PureWhite,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.saveApk, fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    onEnsureSavedThen { saved ->
                                        scope.launch {
                                            isBuildingApk = true
                                            val shareResult = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                    val fileName = ApkBuilder.apkFileName(saved)
                                                    val outFile = File(exportDir, fileName)
                                                    val (count, size) = FileOutputStream(outFile).use { fos ->
                                                        ApkBuilder.buildSignedApk(context, saved, fos)
                                                    }
                                                    Triple(outFile, count, size)
                                                }
                                            }
                                            isBuildingApk = false
                                            shareResult.onSuccess { (file, count, size) ->
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    file
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = APK_MIME_TYPE
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    putExtra(Intent.EXTRA_SUBJECT, "${saved.appName} Android APK")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(shareIntent, "Share Signed APK")
                                                )
                                                onBuildRecorded(
                                                    saved,
                                                    file.name,
                                                    ExportTarget.SHARED_ZIP,
                                                    count,
                                                    size
                                                )
                                            }.onFailure { err ->
                                                onShowMessage(err.localizedMessage ?: "Unable to share signed APK.")
                                            }
                                        }
                                    }
                                },
                                enabled = !isBuildingApk && !hasBlockingErrors,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("share_apk_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, SoftBorderGray)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = MatteBlack, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.shareApk, color = MatteBlack, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (hasBlockingErrors) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = s.resolvePreflightError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Google Play Android App Bundle (.aab) Card
        item(key = "aab_build_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.googlePlayAab)
                GroupedSettingsCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = SoftPillGray,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Inventory2,
                                        contentDescription = "Android App Bundle",
                                        tint = MatteBlack,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AabBuilder.aabFileName(project),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MatteBlack
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = s.aabSpecSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGrayText
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onEnsureSavedThen { saved ->
                                        pendingSaveAabProject = saved
                                        saveAabLauncher.launch(AabBuilder.aabFileName(saved))
                                    }
                                },
                                enabled = !isBuildingAab && !isBuildingApk && !hasBlockingErrors,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("save_aab_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MatteBlack,
                                    contentColor = PureWhite
                                )
                            ) {
                                if (isBuildingAab) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = PureWhite,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(s.saveAab, fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    onEnsureSavedThen { saved ->
                                        scope.launch {
                                            isBuildingAab = true
                                            val shareResult = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                    val fileName = AabBuilder.aabFileName(saved)
                                                    val outFile = File(exportDir, fileName)
                                                    val (count, size) = FileOutputStream(outFile).use { fos ->
                                                        AabBuilder.buildSignedAab(context, saved, fos)
                                                    }
                                                    Triple(outFile, count, size)
                                                }
                                            }
                                            isBuildingAab = false
                                            shareResult.onSuccess { (file, count, size) ->
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    file
                                                )
                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                    type = AAB_MIME_TYPE
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    putExtra(Intent.EXTRA_SUBJECT, "${saved.appName} Android App Bundle (.aab)")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(
                                                    Intent.createChooser(shareIntent, "Share Signed AAB")
                                                )
                                                onBuildRecorded(
                                                    saved,
                                                    file.name,
                                                    ExportTarget.SHARED_AAB,
                                                    count,
                                                    size
                                                )
                                            }.onFailure { err ->
                                                onShowMessage(err.localizedMessage ?: "Unable to share signed AAB.")
                                            }
                                        }
                                    }
                                },
                                enabled = !isBuildingAab && !isBuildingApk && !hasBlockingErrors,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("share_aab_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, SoftBorderGray)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = MatteBlack, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.shareAab, color = MatteBlack, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // Preflight Checklist
        item(key = "preflight_checklist") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = s.preflightChecks)
                GroupedSettingsCard {
                    preflightChecks.forEachIndexed { idx, check ->
                        val icon = when {
                            check.passed -> Icons.Rounded.CheckCircle
                            check.isWarningOnly -> Icons.Rounded.Warning
                            else -> Icons.Rounded.Error
                        }
                        val tint = when {
                            check.passed -> EmeraldReady
                            check.isWarningOnly -> AmberDraft
                            else -> MaterialTheme.colorScheme.error
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = check.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MatteBlack
                                )
                                Text(
                                    text = check.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedGrayText
                                )
                            }
                        }
                        if (idx < preflightChecks.lastIndex) {
                            HorizontalDivider(
                                color = SoftBorderGray,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Manifest & Source Preview
        item(key = "source_inspector") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = s.generatedManifestCode,
                    subtitle = s.generatedManifestSubtitle
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(generatedFiles) { index, file ->
                        val shortName = file.path.substringAfterLast('/')
                        val selected = selectedFileIndex == index
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedFileIndex = index },
                            color = if (selected) MatteBlack else SoftPillGray,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = shortName,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) PureWhite else MutedGrayText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = CodeBg,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CodeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeFile.path,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CodeAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${activeFile.content.lines().size} lines · ${formatFileSize(activeFile.content.toByteArray().size.toLong())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CodeMuted
                                )
                            }
                            TextButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText(activeFile.path, activeFile.content))
                                    onShowMessage("Copied ${activeFile.path.substringAfterLast('/')}")
                                },
                                modifier = Modifier.testTag("copy_generated_code_button")
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy file content",
                                    tint = CodeText,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", color = CodeText)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val hScroll = rememberScrollState()
                        Surface(
                            color = CodeSurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activeFile.content,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = CodeText,
                                modifier = Modifier
                                    .horizontalScroll(hScroll)
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}
