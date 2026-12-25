package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.CloudLicenseRecord
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta

private val RENEW_DAY_OPTIONS = listOf(7, 30, 90, 180, 365)

@Composable
internal fun DeleteLicenseDialog(
    keyToDelete: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("حذف المفتاح غير المستخدم؟") },
        text = { Text("سيتم حذف المفتاح $keyToDelete نهائياً ولن يتمكن أي زبون من استخدامه.") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("حذف", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
internal fun ToggleRevokeLicenseDialog(
    target: CloudLicenseRecord,
    onConfirm: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val willRevoke = !target.revoked
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (willRevoke) "إيقاف / إلغاء الترخيص؟" else "إعادة تفعيل الترخيص؟")
        },
        text = {
            Text(
                if (willRevoke) {
                    "سيتم وضع علامة إيقاف على المفتاح ${target.key} في الخادم وسيتوقف عن العمل عند اتصال الجهاز بالإنترنت."
                } else {
                    "سيتم رفع الإيقاف عن المفتاح ${target.key} وإعادته للعمل."
                }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(willRevoke) }) {
                Text(
                    text = if (willRevoke) "إيقاف الآن" else "إعادة تفعيل",
                    color = if (willRevoke) MaterialTheme.colorScheme.error else DeepEmeraldAction,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
internal fun TransferLicenseDialog(
    target: CloudLicenseRecord,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("نقل الترخيص إلى جهاز جديد؟") },
        text = {
            Text(
                "سيتم فك ارتباط المفتاح ${target.key} بالهاتف القديم وإتاحته لإعادة التفعيل مرة واحدة على هاتف الزبون الجديد مع الاحتفاظ بملاحظته ومدته."
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_transfer_license_btn")
            ) {
                Text("فك الارتباط والنقل", color = HeroOrangeCta, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RenewLicenseDialog(
    target: CloudLicenseRecord,
    onConfirm: (addDays: Int, upgradeToPermanent: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedDays by remember(target.key) { mutableIntStateOf(30) }
    var upgradePermanent by remember(target.key) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تجديد / تمديد الترخيص") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "اختر مدة التمديد للمفتاح ${target.key}:",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RENEW_DAY_OPTIONS.forEach { days ->
                        FilterChip(
                            selected = !upgradePermanent && selectedDays == days,
                            onClick = {
                                upgradePermanent = false
                                selectedDays = days
                            },
                            label = { Text("+$days يوم") },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("renew_days_chip_$days")
                        )
                    }
                    FilterChip(
                        selected = upgradePermanent,
                        onClick = { upgradePermanent = true },
                        label = { Text("ترقية إلى دائم") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("renew_upgrade_permanent_chip")
                    )
                }
                Text(
                    text = if (upgradePermanent) {
                        "سيصبح الترخيص دائماً مدى الحياة عند اتصال الجهاز."
                    } else {
                        "ستُضاف المدة فوق تاريخ الانتهاء الحالي أو من تاريخ اليوم إذا كان منتهياً."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedDays, upgradePermanent) },
                modifier = Modifier.testTag("confirm_renew_license_btn")
            ) {
                Text(
                    text = if (upgradePermanent) "ترقية الآن" else "تمديد الآن",
                    color = DeepEmeraldAction,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
