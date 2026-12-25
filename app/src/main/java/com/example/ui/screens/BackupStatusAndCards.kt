package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.backup.InvoicesOnlyImportMode
import com.example.data.backup.JsonPortableDatabaseBundle
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.core.security.AppSigningFingerprints
import com.example.domain.model.DigitStyle
import com.example.ui.theme.LocalMamoColors
import java.util.concurrent.TimeUnit

enum class BackupFreshnessLevel {
    FRESH,
    STALE,
    NEVER
}

data class BackupFreshnessInfo(
    val level: BackupFreshnessLevel,
    val lastBackupAt: Long?,
    val daysElapsed: Int,
    val titleAr: String,
    val subtitleAr: String
)

fun evaluateBackupFreshness(
    lastLocalBackupAt: Long?,
    lastCloudBackupAt: Long,
    autoBackupEnabled: Boolean,
    nowMillis: Long = System.currentTimeMillis(),
    staleDaysThreshold: Int = 3,
    digitStyle: DigitStyle = DigitStyle.ENGLISH
): BackupFreshnessInfo {
    val latestBackupAt = listOfNotNull(
        lastLocalBackupAt?.takeIf { it > 0L },
        lastCloudBackupAt.takeIf { it > 0L }
    ).maxOrNull()

    if (latestBackupAt == null) {
        val autoNote = if (autoBackupEnabled) {
            "النسخ التلقائي مفعّل، يُنصح بإنشاء أول نسخة احتياطية الآن لحماية بياناتك."
        } else {
            "النسخ التلقائي متوقف حالياً، أنشئ نسخة احتياطية الآن لحماية بيانات المتجر."
        }
        return BackupFreshnessInfo(
            level = BackupFreshnessLevel.NEVER,
            lastBackupAt = null,
            daysElapsed = Int.MAX_VALUE,
            titleAr = "لم يتم إنشاء أي نسخة احتياطية بعد",
            subtitleAr = autoNote
        )
    }

    val diffMillis = (nowMillis - latestBackupAt).coerceAtLeast(0L)
    val daysElapsed = TimeUnit.MILLISECONDS.toDays(diffMillis).toInt()
    val formattedDate = NumberFormatter.formatDateTime(latestBackupAt, digitStyle)

    return if (daysElapsed >= staleDaysThreshold || !autoBackupEnabled) {
        val reason = when {
            daysElapsed >= staleDaysThreshold -> "مضى $daysElapsed يوم على آخر نسخة ($formattedDate)."
            else -> "آخر نسخة في $formattedDate — النسخ التلقائي متوقف حالياً."
        }
        BackupFreshnessInfo(
            level = BackupFreshnessLevel.STALE,
            lastBackupAt = latestBackupAt,
            daysElapsed = daysElapsed,
            titleAr = if (daysElapsed >= staleDaysThreshold) {
                "تذكير: حان وقت النسخ الاحتياطي"
            } else {
                "تنبيه: النسخ التلقائي متوقف"
            },
            subtitleAr = "$reason يُنصح بحفظ نسخة جديدة الآن."
        )
    } else {
        val ageLabel = when (daysElapsed) {
            0 -> "اليوم"
            1 -> "منذ يوم واحد"
            else -> "منذ $daysElapsed أيام"
        }
        BackupFreshnessInfo(
            level = BackupFreshnessLevel.FRESH,
            lastBackupAt = latestBackupAt,
            daysElapsed = daysElapsed,
            titleAr = "بياناتك محمية — آخر نسخة $ageLabel",
            subtitleAr = "آخر نسخة احتياطية ناجحة: $formattedDate"
        )
    }
}

@Composable
fun BackupReminderBanner(
    info: BackupFreshnessInfo,
    actionLabel: String,
    isBusy: Boolean = false,
    onDarkBackground: Boolean = false,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalMamoColors.current
    val (accent, container, icon) = when (info.level) {
        BackupFreshnessLevel.FRESH -> Triple(
            ext.profit,
            if (onDarkBackground) ext.profit.copy(alpha = 0.22f) else ext.profitContainer.copy(alpha = 0.65f),
            Icons.Filled.CheckCircle
        )
        BackupFreshnessLevel.STALE -> Triple(
            ext.warning,
            if (onDarkBackground) ext.warning.copy(alpha = 0.22f) else ext.warningContainer.copy(alpha = 0.85f),
            Icons.Filled.Warning
        )
        BackupFreshnessLevel.NEVER -> Triple(
            ext.loss,
            if (onDarkBackground) ext.loss.copy(alpha = 0.24f) else ext.lossContainer.copy(alpha = 0.85f),
            Icons.Filled.Warning
        )
    }
    val titleColor = if (onDarkBackground) Color.White else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (onDarkBackground) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        border = BorderStroke(1.dp, accent.copy(alpha = if (onDarkBackground) 0.65f else 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("backup_reminder_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = info.titleAr,
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = info.titleAr,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = info.subtitleAr,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Button(
                onClick = onAction,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("backup_reminder_action_btn")
            ) {
                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(actionLabel, maxLines = 1, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun BackupSelectiveExportCard(
    isBusy: Boolean,
    onExportInvoicesOnlySaf: () -> Unit,
    onShareInvoicesOnlyJson: () -> Unit,
    onImportInvoicesOnly: () -> Unit,
    onExportCatalogOnlySaf: () -> Unit,
    onShareCatalogOnlyJson: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "تصدير واستيراد انتقائي (فواتير فقط / تصنيفات وأصناف فقط)",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                "تصدير الفواتير بشكل شامل (المبيعات، المشتريات، التقسيط، الديون، الدفعات، المرتجعات والبنود) أو تصدير التصنيفات والأصناف فقط دون بقية السجلات.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("1) الفواتير بشكل شامل فقط", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onExportInvoicesOnlySaf,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("export_invoices_only_saf_btn")
                ) {
                    Text("تصدير فواتير فقط", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onShareInvoicesOnlyJson,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("share_invoices_only_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مشاركة الفواتير", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(
                onClick = onImportInvoicesOnly,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("import_invoices_only_btn")
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("استيراد فواتير فقط (دون المساس بالأصناف أو الإعدادات)")
            }

            HorizontalDivider()

            Text("2) التصنيفات والأصناف فقط", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onExportCatalogOnlySaf,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("export_catalog_only_saf_btn")
                ) {
                    Text("تصدير تصنيفات وأصناف", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onShareCatalogOnlyJson,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("share_catalog_only_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("مشاركة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun BackupSigningFingerprintsCard(
    signingFingerprints: AppSigningFingerprints
) {
    val clipboardManager = LocalClipboardManager.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(6.dp))
                Text("معلومات التوقيع الرقمي للتطبيق (للقراءة فقط)", fontWeight = FontWeight.Bold)
            }
            Text(
                "المعرّف: ${signingFingerprints.packageName} • الإصدار: ${signingFingerprints.versionName}",
                style = MaterialTheme.typography.bodySmall
            )
            Text("SHA-1: ${signingFingerprints.sha1}", style = MaterialTheme.typography.labelSmall)
            Text("SHA-256: ${signingFingerprints.sha256}", style = MaterialTheme.typography.labelSmall)
            OutlinedButton(
                onClick = {
                    clipboardManager.setText(
                        AnnotatedString("Package: ${signingFingerprints.packageName}\nSHA-1: ${signingFingerprints.sha1}\nSHA-256: ${signingFingerprints.sha256}")
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("copy_signing_fingerprints_btn")
            ) {
                Text("نسخ بصمات التوقيع SHA-1 / SHA-256")
            }
        }
    }
}

@Composable
fun InvoicesOnlyImportConfirmDialog(
    bundle: JsonPortableDatabaseBundle,
    onConfirmMode: (InvoicesOnlyImportMode) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    val summary = bundle.invoiceExportSummary
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("invoices_only_import_dialog"),
        title = { Text("استيراد الفواتير فقط", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "فواتير البيع: ${bundle.salesInvoices.size} • فواتير الشراء: ${bundle.purchaseInvoices.size} • البنود: ${bundle.salesInvoiceItems.size + bundle.purchaseInvoiceItems.size}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "الدفعات المرتبطة: ${bundle.payments.size} • الديون المرتبطة: ${bundle.debts.size} • المرتجعات: ${bundle.returns.size}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (summary != null) {
                    Text(
                        "نقدي: ${summary.cashInvoicesCount} • تقسيط: ${summary.installmentInvoicesCount} • دين: ${summary.debtInvoicesCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "لن تتأثر الأصناف أو التصنيفات أو المستخدمون الحاليون، وسيتم أخذ نسخة أمان (.db) تلقائياً قبل الاستيراد.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.profit
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onConfirmMode(InvoicesOnlyImportMode.SKIP_DUPLICATES) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("invoices_import_skip_duplicates_btn")
                ) {
                    Text(InvoicesOnlyImportMode.SKIP_DUPLICATES.labelAr)
                }
                OutlinedButton(
                    onClick = { onConfirmMode(InvoicesOnlyImportMode.UPSERT_OVERWRITE) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("invoices_import_upsert_btn")
                ) {
                    Text(InvoicesOnlyImportMode.UPSERT_OVERWRITE.labelAr)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 48.dp)
                ) {
                    Text("إلغاء")
                }
            }
        }
    )
}
