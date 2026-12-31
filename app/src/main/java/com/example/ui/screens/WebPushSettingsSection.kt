package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.WebAppProject
import com.example.generator.WebMessageSender
import com.example.ui.components.GroupedSettingsCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingSwitchRow
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBorderGray
import com.example.ui.theme.SoftPillGray
import kotlinx.coroutines.launch

private val POLL_INTERVAL_OPTIONS = listOf(15L, 30L, 60L, 120L)

private const val WEB_PUSH_API_GUIDE = """// 1. Server JSON endpoint response (GET):
{
  "messages": [
    {
      "id": "msg_1001",
      "title": "New Update",
      "body": "Tap to open the latest message.",
      "url": "https://your-site.com/inbox"
    }
  ]
}

// 2. Inside your webpage JavaScript (works in generated APK/AAB):
window.Web2ApkPush?.notify("Hello", "Instant notification", location.href);
window.Web2ApkPush?.configure("https://your-site.com/api/messages.json", "", 15);
window.Web2ApkPush?.checkNow();"""

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebPushSettingsSection(
    project: WebAppProject,
    onUpdateDraft: ((WebAppProject) -> WebAppProject) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    var showSenderDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(title = s.bgWebMessages)
            Text(
                text = s.bgWebMessagesSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedGrayText
            )
        }

        GroupedSettingsCard {
            SettingSwitchRow(
                title = s.bgPushToggleTitle,
                subtitle = s.bgPushToggleSubtitle,
                checked = project.bgPushEnabled,
                onCheckedChange = { enabled ->
                    onUpdateDraft { it.copy(bgPushEnabled = enabled) }
                },
                testTag = "switch_bg_push",
                showDivider = true
            )

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (project.bgPushEnabled) EmeraldReady else MutedGrayText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = s.bgPushKeepAliveHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MatteBlack
                        )
                    }
                }

                OutlinedTextField(
                    value = project.bgPushEndpointUrl,
                    onValueChange = { url ->
                        onUpdateDraft { it.copy(bgPushEndpointUrl = url.take(500)) }
                    },
                    label = { Text(s.messageEndpointUrl) },
                    placeholder = { Text("https://your-site.com/api/messages.json") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bg_push_endpoint_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = s.pollInterval,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MatteBlack
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        POLL_INTERVAL_OPTIONS.forEach { mins ->
                            PillOptionChip(
                                label = "${mins}m",
                                selected = project.bgPushIntervalMinutes == mins,
                                onClick = {
                                    onUpdateDraft { it.copy(bgPushIntervalMinutes = mins) }
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = project.bgPushAuthHeader,
                    onValueChange = { hdr ->
                        onUpdateDraft { it.copy(bgPushAuthHeader = hdr.take(300)) }
                    },
                    label = { Text(s.messageAuthHeader) },
                    placeholder = { Text("Bearer your-token") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bg_push_auth_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showSenderDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_message_sender_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MatteBlack,
                            contentColor = PureWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.openMessageSender, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Web2APK Push Guide", WEB_PUSH_API_GUIDE))
                            onShowMessage("Copied JSON & Web2ApkPush JS guide")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("copy_push_api_guide_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftBorderGray)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = MatteBlack,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(s.copyApiExample, color = MatteBlack, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (showSenderDialog) {
        WebMessageSenderDialog(
            project = project,
            onUpdateEndpoint = { newEndpoint ->
                onUpdateDraft { it.copy(bgPushEndpointUrl = newEndpoint.take(500)) }
            },
            onDismiss = { showSenderDialog = false }
        )
    }
}

@Composable
private fun WebMessageSenderDialog(
    project: WebAppProject,
    onUpdateEndpoint: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    var endpoint by remember { mutableStateOf(project.bgPushEndpointUrl) }
    var title by remember { mutableStateOf(project.appName.ifBlank { "Web Update" }) }
    var body by remember { mutableStateOf("") }
    var targetUrl by remember { mutableStateOf(project.websiteUrl) }
    var isBusy by remember { mutableStateOf(false) }
    var statusOk by remember { mutableStateOf<Boolean?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    tint = MatteBlack,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = s.sendWebMessageTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MatteBlack
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = {
                        endpoint = it.take(500)
                        onUpdateEndpoint(endpoint)
                    },
                    label = { Text(s.messageEndpointUrl) },
                    placeholder = { Text("https://your-site.com/api/messages.json") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sender_endpoint_input")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text(s.messageTitleLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sender_title_input")
                )

                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it.take(500) },
                    label = { Text(s.messageBodyLabel) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sender_body_input")
                )

                OutlinedTextField(
                    value = targetUrl,
                    onValueChange = { targetUrl = it.take(500) },
                    label = { Text(s.messageUrlLabel) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sender_url_input")
                )

                if (statusText != null) {
                    val isSuccess = statusOk == true
                    Surface(
                        color = if (isSuccess) EmeraldReady.copy(alpha = 0.12f) else MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (isSuccess) EmeraldReady else MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = statusText.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSuccess) MatteBlack else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                statusText = null
                                val res = WebMessageSender.testFetchEndpoint(
                                    endpointUrl = endpoint,
                                    authHeader = project.bgPushAuthHeader
                                )
                                isBusy = false
                                statusOk = res.ok && res.messageCount > 0
                                statusText = when {
                                    res.ok && res.messageCount > 0 ->
                                        "HTTP ${res.statusCode} · ${res.messageCount} msg(s)\nLatest: ${res.previewTitle} — ${res.previewBody}".trim()
                                    res.error != null -> res.error
                                    else -> "HTTP ${res.statusCode}"
                                }
                            }
                        },
                        enabled = !isBusy && endpoint.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("test_fetch_endpoint_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SoftBorderGray)
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MatteBlack)
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = MatteBlack, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.testFetchEndpoint, color = MatteBlack, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                statusText = null
                                val res = WebMessageSender.sendMessage(
                                    endpointUrl = endpoint,
                                    authHeader = project.bgPushAuthHeader,
                                    title = title,
                                    body = body,
                                    targetUrl = targetUrl,
                                    appName = project.appName
                                )
                                isBusy = false
                                statusOk = res.ok
                                statusText = if (res.ok) {
                                    "Sent (HTTP ${res.statusCode})${if (res.responseSnippet.isNotBlank()) " · ${res.responseSnippet.take(80)}" else ""}"
                                } else {
                                    res.error ?: "Failed to send message."
                                }
                            }
                        },
                        enabled = !isBusy && endpoint.isNotBlank() && (title.isNotBlank() || body.isNotBlank()),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("send_web_message_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MatteBlack,
                            contentColor = PureWhite
                        )
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = PureWhite)
                        } else {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.sendMessageNow, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text(s.done, color = MatteBlack, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
