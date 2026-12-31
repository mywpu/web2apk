package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DomainRoutingHelper
import com.example.data.GroupedSite
import com.example.data.ProjectValidator
import com.example.data.WebAppProject
import com.example.ui.components.GroupedSettingsCard
import com.example.ui.components.ProjectIconStorage
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingSwitchRow
import com.example.ui.components.parseHexColor
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import com.example.ui.theme.SoftPillGray

@Composable
fun GroupedSitesSection(
    project: WebAppProject,
    iconVersion: Int,
    isFetchingSiteIcons: Boolean,
    onUpdateDraft: ((WebAppProject) -> WebAppProject) -> Unit,
    onFetchSingleSiteIcon: (url: String, siteKey: String) -> Unit,
    onFetchAllSiteIcons: () -> Unit,
    onCreateBundleCollageIcon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val projectKey = project.id.ifBlank { "draft_current" }
    val parsedSites = remember(project.groupedSites) {
        project.groupedSites.take(12).mapIndexed { idx, wire -> GroupedSite.fromWire(wire, idx) }
    }

    var newSiteUrl by remember { mutableStateOf("") }
    var newSiteLabel by remember { mutableStateOf("") }
    var showBulkDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(title = s.groupedSitesTitle)
            Text(
                text = s.groupedSitesSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedGrayText
            )
        }

        GroupedSettingsCard {
            SettingSwitchRow(
                title = s.groupedSitesToggleTitle,
                subtitle = s.groupedSitesToggleSubtitle,
                checked = project.groupedSitesEnabled,
                onCheckedChange = { enabled ->
                    onUpdateDraft { current ->
                        if (enabled && current.groupedSites.isEmpty() && current.websiteUrl.isNotBlank()) {
                            val normalized = ProjectValidator.normalizeUrl(current.websiteUrl)
                            val seed = GroupedSite(
                                label = current.appName.trim().ifEmpty { GroupedSite.inferLabelFromUrl(normalized) },
                                url = normalized
                            )
                            current.copy(
                                groupedSitesEnabled = true,
                                groupedSites = listOf(seed.toWire())
                            )
                        } else {
                            current.copy(groupedSitesEnabled = enabled)
                        }
                    }
                },
                testTag = "switch_grouped_sites",
                showDivider = project.groupedSitesEnabled
            )

            if (project.groupedSitesEnabled) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (parsedSites.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = SoftPillGray,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = s.bundledSitesCount(parsedSites.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MatteBlack,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                text = "${parsedSites.size} / 12",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGrayText
                            )
                        }

                        parsedSites.forEachIndexed { idx, site ->
                            val siteKey = site.effectiveIconKey(idx)
                            val siteBitmap = remember(projectKey, siteKey, iconVersion) {
                                val f = ProjectIconStorage.siteIconFile(context, projectKey, siteKey)
                                if (f.exists() && f.length() > 0L) {
                                    runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
                                } else {
                                    null
                                }
                            }
                            val hostLabel = remember(site.url) {
                                DomainRoutingHelper.normalizeHost(site.url).ifEmpty { site.url }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, SoftBorderGray, RoundedCornerShape(14.dp))
                                    .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(parseHexColor(project.primaryColorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (siteBitmap != null) {
                                        Image(
                                            bitmap = siteBitmap,
                                            contentDescription = "${site.label} icon",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Text(
                                            text = site.label.take(2).uppercase(),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = PureWhite
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = site.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MatteBlack,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = hostLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedGrayText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = { onFetchSingleSiteIcon(site.url, siteKey) },
                                    modifier = Modifier.testTag("fetch_site_icon_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Fetch icon for ${site.label}",
                                        tint = MutedGrayText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        onUpdateDraft { current ->
                                            val updated = current.groupedSites.toMutableList()
                                            if (idx in updated.indices) updated.removeAt(idx)
                                            current.copy(groupedSites = updated)
                                        }
                                    },
                                    modifier = Modifier.testTag("remove_grouped_site_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove ${site.label}",
                                        tint = MatteBlack,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (parsedSites.size < 12) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newSiteUrl,
                                onValueChange = { newSiteUrl = it.take(400) },
                                label = { Text(s.siteUrlLabel) },
                                placeholder = { Text("https://docs.example.com") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("grouped_site_url_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newSiteLabel,
                                    onValueChange = { newSiteLabel = it.take(24) },
                                    label = { Text(s.siteNameOptional) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grouped_site_label_input")
                                )
                                Button(
                                    onClick = {
                                        val normalized = ProjectValidator.normalizeUrl(newSiteUrl)
                                        if (normalized.length >= 10) {
                                            val lbl = newSiteLabel.trim().ifEmpty {
                                                GroupedSite.inferLabelFromUrl(normalized)
                                            }
                                            val item = GroupedSite(label = lbl, url = normalized)
                                            val siteKey = item.effectiveIconKey(parsedSites.size)
                                            onUpdateDraft { current ->
                                                val nextSites = (current.groupedSites + item.toWire()).take(12)
                                                val nextMainUrl = if (current.websiteUrl.isBlank() || current.websiteUrl == "https://example.com") {
                                                    normalized
                                                } else {
                                                    current.websiteUrl
                                                }
                                                current.copy(
                                                    websiteUrl = nextMainUrl,
                                                    groupedSites = nextSites
                                                )
                                            }
                                            onFetchSingleSiteIcon(normalized, siteKey)
                                            newSiteUrl = ""
                                            newSiteLabel = ""
                                        }
                                    },
                                    enabled = newSiteUrl.trim().length >= 4,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MatteBlack,
                                        contentColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("add_grouped_site_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(s.addSite, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showBulkDialog = true },
                            enabled = parsedSites.size < 12,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftBorderGray),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("bulk_add_sites_button")
                        ) {
                            Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = MatteBlack, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.pasteMultipleUrls, color = MatteBlack, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Button(
                            onClick = onFetchAllSiteIcons,
                            enabled = !isFetchingSiteIcons && parsedSites.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MatteBlack,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("fetch_all_site_icons_button")
                        ) {
                            if (isFetchingSiteIcons) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = PureWhite
                                )
                            } else {
                                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.fetchAllSiteIcons, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    if (parsedSites.size >= 2) {
                        OutlinedButton(
                            onClick = onCreateBundleCollageIcon,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftBorderGray),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("make_bundle_collage_icon_button")
                        ) {
                            Icon(Icons.Rounded.GridView, contentDescription = null, tint = MatteBlack, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(s.makeBundleIcon, color = MatteBlack, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    if (showBulkDialog) {
        BulkPasteSitesDialog(
            remainingSlots = (12 - parsedSites.size).coerceAtLeast(0),
            onAddSites = { addedSites ->
                onUpdateDraft { current ->
                    val merged = (current.groupedSites + addedSites.map { it.toWire() }).take(12)
                    val nextMain = if ((current.websiteUrl.isBlank() || current.websiteUrl == "https://example.com") && addedSites.isNotEmpty()) {
                        addedSites.first().url
                    } else {
                        current.websiteUrl
                    }
                    current.copy(websiteUrl = nextMain, groupedSites = merged)
                }
                addedSites.forEachIndexed { i, site ->
                    onFetchSingleSiteIcon(site.url, site.effectiveIconKey(parsedSites.size + i))
                }
                showBulkDialog = false
            },
            onDismiss = { showBulkDialog = false }
        )
    }
}

@Composable
private fun BulkPasteSitesDialog(
    remainingSlots: Int,
    onAddSites: (List<GroupedSite>) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    var rawText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = s.pasteMultipleUrls,
                fontWeight = FontWeight.Bold,
                color = MatteBlack
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = s.pasteMultipleUrlsHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrayText
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it.take(3000) },
                    placeholder = {
                        Text("https://site1.com\nhttps://site2.org\nhttps://site3.io")
                    },
                    minLines = 5,
                    maxLines = 8,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_sites_multiline_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = rawText.lines()
                        .map { it.trim() }
                        .filter { it.length >= 4 && it.contains('.') }
                        .take(remainingSlots)
                        .map { rawLine ->
                            val url = ProjectValidator.normalizeUrl(rawLine)
                            GroupedSite(
                                label = GroupedSite.inferLabelFromUrl(url),
                                url = url
                            )
                        }
                    if (parsed.isNotEmpty()) {
                        onAddSites(parsed)
                    } else {
                        onDismiss()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MatteBlack,
                    contentColor = PureWhite
                ),
                modifier = Modifier.testTag("confirm_bulk_sites_button")
            ) {
                Text(s.addSite)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel, color = MutedGrayText)
            }
        }
    )
}
