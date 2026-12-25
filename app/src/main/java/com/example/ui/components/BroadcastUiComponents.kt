package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AppBroadcast
import com.example.data.repository.BroadcastSeverity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import com.example.ui.theme.LocalMamoColors

@Composable
fun BroadcastAnnouncementBanner(
    broadcast: AppBroadcast,
    onDismiss: () -> Unit,
    onOpenNotifications: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    val (accent, container) = when (broadcast.severity) {
        BroadcastSeverity.IMPORTANT -> ext.loss to ext.lossContainer
        BroadcastSeverity.WARNING -> ext.warning to ext.warningContainer
        BroadcastSeverity.INFO -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        onClick = { onOpenNotifications?.invoke() },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("broadcast_announcement_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Campaign,
                contentDescription = broadcast.severity.labelAr,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = broadcast.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                Text(
                    text = broadcast.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(48.dp).testTag("broadcast_banner_dismiss_btn")
            ) {
                Icon(Icons.Filled.Close, contentDescription = "إخفاء الإشعار", tint = accent)
            }
        }
    }
}

@Composable
fun BroadcastAdminSection(
    broadcasts: List<AppBroadcast>,
    isPublishing: Boolean,
    statusMessage: String?,
    errorMessage: String?,
    onPublish: (String, String, BroadcastSeverity) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf(BroadcastSeverity.INFO) }

    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("broadcast_admin_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "broadcast_composer") {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("إرسال إشعار لجميع مستخدمي التطبيق", fontWeight = FontWeight.ExtraBold)
                    }
                    Text(
                        "سيظهر هذا الإشعار فوراً داخل التطبيق لدى جميع الأجهزة المتصلة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 120) title = it },
                        label = { Text("عنوان الإشعار *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("broadcast_title_input")
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { if (it.length <= 600) message = it },
                        label = { Text("نص الإشعار *") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("broadcast_message_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BroadcastSeverity.entries.forEach { sev ->
                            FilterChip(
                                selected = severity == sev,
                                onClick = { severity = sev },
                                label = { Text(sev.labelAr) },
                                modifier = Modifier.testTag("broadcast_severity_${sev.name.lowercase()}")
                            )
                        }
                    }
                    if (!errorMessage.isNullOrBlank()) {
                        Text(errorMessage, color = ext.loss, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!statusMessage.isNullOrBlank()) {
                        Text(statusMessage, color = ext.profit, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        enabled = !isPublishing && title.trim().length >= 2 && message.trim().length >= 2,
                        onClick = {
                            onPublish(title.trim(), message.trim(), severity)
                            title = ""
                            message = ""
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("broadcast_publish_btn")
                    ) {
                        if (isPublishing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إرسال الإشعار الآن", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (broadcasts.isEmpty()) {
            item(key = "broadcast_empty") {
                EmptyStateView(
                    icon = Icons.Filled.Campaign,
                    title = "لا توجد إشعارات عامة مرسلة",
                    subtitle = "أرسل أول إشعار إداري ليصل لجميع مستخدمي التطبيق."
                )
            }
        } else {
            items(broadcasts, key = { it.id }) { bc ->
                val (badgeBg, badgeFg) = when (bc.severity) {
                    BroadcastSeverity.IMPORTANT -> ext.lossContainer to ext.loss
                    BroadcastSeverity.WARNING -> ext.warningContainer to ext.warning
                    BroadcastSeverity.INFO -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(bc.title, fontWeight = FontWeight.Bold)
                                StatusPill(label = bc.severity.labelAr, containerColor = badgeBg, contentColor = badgeFg)
                            }
                            Text(bc.message, style = MaterialTheme.typography.bodySmall)
                            bc.createdAtMillis?.let { ts ->
                                Text(
                                    NumberFormatter.formatDateTime(ts, DigitStyle.ENGLISH),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDelete(bc.id) },
                            modifier = Modifier.size(48.dp).testTag("broadcast_delete_btn_${bc.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف الإشعار", tint = ext.loss)
                        }
                    }
                }
            }
        }
    }
}
