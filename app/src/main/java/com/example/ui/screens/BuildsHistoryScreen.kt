package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BuildRecord
import com.example.data.ExportTarget
import com.example.data.WebAppProject
import com.example.ui.UiState
import com.example.ui.components.GroupedSettingsCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatFileSize
import com.example.ui.theme.CodeBg
import com.example.ui.theme.CodeText
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BuildsHistoryScreen(
    buildsState: UiState<List<BuildRecord>>,
    projects: List<WebAppProject>,
    onOpenProject: (WebAppProject) -> Unit,
    onDeleteBuild: (BuildRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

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
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "history_title") {
                Column {
                    Text(
                        text = "APK Builds",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MatteBlack
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your signed Android .apk exports synced to your account",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedGrayText
                    )
                }
            }

            item(key = "compile_guide") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "APK Signing & Install")
                    GroupedSettingsCard {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Every generated .apk embeds your website icon, custom package ID, and WebView settings. Files are 4-byte aligned and signed with APK Signature Scheme v1 & v2 for direct installation on Android 7.0+.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGrayText
                            )
                        }
                    }
                }
            }

            when (buildsState) {
                is UiState.Loading -> {
                    item(key = "loading_builds") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MatteBlack, strokeWidth = 2.5.dp)
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "error_builds") {
                        Surface(
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = buildsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    val builds = buildsState.data
                    if (builds.isEmpty()) {
                        item(key = "empty_builds") {
                            GroupedSettingsCard {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Icon(
                                        Icons.Rounded.Archive,
                                        contentDescription = null,
                                        tint = MutedGrayText,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = stringResource(R.string.empty_builds_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MatteBlack
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.empty_builds_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedGrayText
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "builds_header") {
                            SectionHeader(title = "Export Log (${builds.size})")
                        }
                        items(builds, key = { it.id }) { record ->
                            val matchingProject = projects.firstOrNull { it.id == record.projectId }
                            val timestampLabel = remember(record.createdAt) {
                                val date = record.createdAt?.let { Date(it) } ?: Date()
                                dateFormatter.format(date)
                            }
                            Surface(
                                color = PureWhite,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, SoftBorderGray),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("build_record_${record.id}")
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Completed build",
                                            tint = EmeraldReady,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = record.appName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MatteBlack,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = record.artifactName,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedGrayText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onDeleteBuild(record) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete build log",
                                                tint = MutedGrayText
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "v${record.versionName} (${record.versionCode}) · ${record.fileCount} files · ${formatFileSize(record.archiveSizeBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedGrayText,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${ExportTarget.fromWire(record.exportTarget).label} · $timestampLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MutedGrayText
                                        )
                                    }

                                    if (matchingProject != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        TextButton(
                                            onClick = { onOpenProject(matchingProject) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.OpenInNew,
                                                contentDescription = null,
                                                tint = MatteBlack,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Open in Builder",
                                                color = MatteBlack,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}
