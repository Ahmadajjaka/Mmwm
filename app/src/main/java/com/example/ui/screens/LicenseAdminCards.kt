package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.AdminAuditLogRecord
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseTypeOption
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.VibrantEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LicenseStatusBadge(
    val label: String,
    val bg: Color,
    val fg: Color
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LicenseMonitorCard(
    record: CloudLicenseRecord,
    isCopied: Boolean,
    isDeleting: Boolean,
    isTogglingRevoke: Boolean,
    isTransferring: Boolean,
    isRenewing: Boolean,
    dateFormatter: SimpleDateFormat,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRequestRenew: () -> Unit,
    onRequestTransfer: () -> Unit,
    onRequestToggleRevoke: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    val badge = when {
        record.revoked -> LicenseStatusBadge("موقوف ⛔", errorColor.copy(alpha = 0.14f), errorColor)
        record.used && record.isExpiredNow -> LicenseStatusBadge("منتهي ⌛", errorColor.copy(alpha = 0.14f), errorColor)
        record.isExpiringSoon -> LicenseStatusBadge(
            if (record.effectiveClockRollback) "مثبّت: ${record.daysRemaining ?: 0} يوم" else "باقي ${record.daysRemaining ?: 0} يوم",
            HeroOrangeCta.copy(alpha = 0.18f),
            HeroOrangeCta
        )
        record.used -> LicenseStatusBadge("مُفعّل ✓", HeroOrangeCta.copy(alpha = 0.14f), HeroOrangeCta)
        else -> LicenseStatusBadge("متاح", DeepEmeraldAction.copy(alpha = 0.14f), DeepEmeraldAction)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, badge.fg.copy(alpha = 0.30f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("license_item_${record.key}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = record.key,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        letterSpacing = 0.8.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    modifier = Modifier.weight(1f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MamoGlassColors.BlueTint
                    ) {
                        val termText = if (record.licenseType == LicenseTypeOption.PERMANENT && record.durationDays == 0) {
                            record.licenseType.labelAr
                        } else {
                            "${record.durationDays} يوم"
                        }
                        Text(
                            text = termText,
                            color = MamoGlassColors.BlueRoyal,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badge.bg
                    ) {
                        Text(
                            text = badge.label,
                            color = badge.fg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (record.note.isNotBlank()) {
                Text(
                    text = "الزبون / الملاحظة: ${record.note}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            record.createdAtMillis?.let { created ->
                Text(
                    text = "تاريخ الإنشاء: ${dateFormatter.format(Date(created))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (record.transferCount > 0) {
                Text(
                    text = "عدد مرات نقل الجهاز: ${record.transferCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MamoGlassColors.BlueRoyal,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (record.used) {
                record.activatedAtMillis?.let { activated ->
                    Text(
                        text = "تاريخ التفعيل: ${dateFormatter.format(Date(activated))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HeroOrangeCta,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                record.lastSeenAtMillis?.let { lastSeen ->
                    Text(
                        text = "آخر اتصال بالجهاز: ${dateFormatter.format(Date(lastSeen))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepEmeraldAction,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                record.expiresAtMillis?.let { expires ->
                    val remainingLabel = record.daysRemaining?.let { d ->
                        when {
                            d <= 0 -> " (منتهي)"
                            record.effectiveClockRollback -> " (المتبقي المثبّت $d يوم)"
                            else -> " (متبقي $d يوم)"
                        }
                    }.orEmpty()
                    Text(
                        text = "تاريخ الانتهاء: ${dateFormatter.format(Date(expires))}$remainingLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (record.isExpiredNow || record.isExpiringSoon || record.effectiveClockRollback) errorColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (record.isExpiredNow || record.isExpiringSoon || record.effectiveClockRollback) FontWeight.Bold else FontWeight.Normal
                    )
                }
                if (!record.deviceFingerprint.isNullOrBlank()) {
                    val shortFp = record.deviceFingerprint.take(12).uppercase(Locale.US).chunked(4).joinToString("-")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "بصمة الجهاز: $shortFp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = "نسخ المفتاح",
                        tint = if (isCopied) VibrantEmerald else MamoGlassColors.BlueRoyal,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (!record.used) {
                    IconButton(onClick = onShare) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "إرسال المفتاح",
                            tint = DeepEmeraldAction,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRequestRenew,
                        enabled = !isRenewing,
                        modifier = Modifier.testTag("renew_license_${record.key}")
                    ) {
                        if (isRenewing) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Autorenew,
                                contentDescription = "تعديل أو تمديد مدة الترخيص",
                                tint = MamoGlassColors.BlueRoyal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRequestDelete,
                        enabled = !isDeleting
                    ) {
                        if (isDeleting) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "حذف المفتاح غير المستخدم",
                                tint = errorColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else {
                    IconButton(
                        onClick = onRequestRenew,
                        enabled = !isRenewing,
                        modifier = Modifier.testTag("renew_license_${record.key}")
                    ) {
                        if (isRenewing) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Autorenew,
                                contentDescription = "تجديد أو تمديد مدة الترخيص",
                                tint = DeepEmeraldAction,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRequestTransfer,
                        enabled = !isTransferring,
                        modifier = Modifier.testTag("transfer_license_${record.key}")
                    ) {
                        if (isTransferring) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.SwapHoriz,
                                contentDescription = "نقل الترخيص لجهاز جديد",
                                tint = MamoGlassColors.BlueRoyal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onRequestToggleRevoke,
                        enabled = !isTogglingRevoke,
                        modifier = Modifier.testTag("toggle_revoke_license_${record.key}")
                    ) {
                        if (isTogglingRevoke) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(
                                imageVector = if (record.revoked) Icons.Filled.Restore else Icons.Filled.Block,
                                contentDescription = if (record.revoked) "إعادة تفعيل الترخيص" else "إيقاف / إلغاء الترخيص",
                                tint = if (record.revoked) DeepEmeraldAction else errorColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AdminAuditLogCard(
    log: AdminAuditLogRecord,
    dateFormatter: SimpleDateFormat,
    extBorder: Color
) {
    val (accent, badgeLabel) = when (log.action) {
        "GENERATE_LICENSE" -> DeepEmeraldAction to "توليد مفتاح"
        "BATCH_GENERATE_LICENSES" -> DeepEmeraldAction to "توليد دفعة"
        "RENEW_LICENSE" -> MamoGlassColors.BlueRoyal to "تجديد مدة"
        "TRANSFER_RESET_LICENSE" -> HeroOrangeCta to "نقل لجهاز جديد"
        "REVOKE_LICENSE" -> MaterialTheme.colorScheme.error to "إيقاف ترخيص"
        "RESTORE_LICENSE" -> MamoGlassColors.BlueRoyal to "إعادة تفعيل"
        "DELETE_UNUSED_LICENSE" -> HeroOrangeCta to "حذف غير مستخدم"
        "OWNER_SIGN_OUT" -> MamoGlassColors.SlateMute to "خروج المالك"
        else -> MamoGlassColors.BlueRoyal to "توثيق جلسة"
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, extBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_audit_item_${log.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeLabel,
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                log.createdAtMillis?.let { ts ->
                    Text(
                        text = dateFormatter.format(Date(ts)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = log.details,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
            if (!log.licenseKey.isNullOrBlank()) {
                Text(
                    text = log.licenseKey,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textDirection = TextDirection.Ltr
                    ),
                    color = MamoGlassColors.SlateMute
                )
            }
        }
    }
}
