package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.CloudLicenseRecord
import com.example.data.repository.LicenseTypeOption
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.OwnerGateLockUiState

internal enum class LicenseFilterMode(val label: String) {
    ALL("الكل"),
    UNUSED("متاح"),
    USED("مُفعّل"),
    EXPIRING("قريب الانتهاء"),
    REVOKED("موقوف")
}

internal val BATCH_COUNT_PRESETS = listOf(1, 3, 5, 10, 20)

private data class OwnerGateBannerStyle(
    val bg: Color,
    val border: Color,
    val iconTint: Color,
    val title: String,
    val subtitle: String
)

@Composable
internal fun OwnerGateStatusBanner(
    lockState: OwnerGateLockUiState,
    onRetryLockGate: () -> Unit,
    onRecheckGate: () -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    val style = when (lockState) {
        OwnerGateLockUiState.LockedOnServer -> OwnerGateBannerStyle(
            bg = DeepEmeraldAction.copy(alpha = 0.10f),
            border = VibrantEmerald.copy(alpha = 0.45f),
            iconTint = DeepEmeraldAction,
            title = "بوابة الدخول مقفولة ومربوطة بجهازك ✓",
            subtitle = "لن تظهر نافذة Google على الهواتف الأخرى، ويمكن لجهازك استعادة الدخول حتى بعد مسح التخزين."
        )
        OwnerGateLockUiState.Syncing,
        OwnerGateLockUiState.Unknown -> OwnerGateBannerStyle(
            bg = MamoGlassColors.BlueTint,
            border = MamoGlassColors.BlueRoyal.copy(alpha = 0.35f),
            iconTint = MamoGlassColors.BlueRoyal,
            title = "جاري تأكيد قفل البوابة على الخادم...",
            subtitle = "يتم التحقق من ربط القفل ببصمة جهازك وحماية الهواتف الأخرى."
        )
        OwnerGateLockUiState.UnlockedOnServer -> OwnerGateBannerStyle(
            bg = HeroOrangeCta.copy(alpha = 0.12f),
            border = HeroOrangeCta.copy(alpha = 0.50f),
            iconTint = HeroOrangeCta,
            title = "تنبيه: البوابة غير مقفولة حالياً",
            subtitle = "اضغط على زر التفعيل الآن لمنع ظهور نافذة الدخول على الأجهزة الأخرى."
        )
        is OwnerGateLockUiState.Error -> OwnerGateBannerStyle(
            bg = errorColor.copy(alpha = 0.10f),
            border = errorColor.copy(alpha = 0.45f),
            iconTint = errorColor,
            title = "تعذر تأكيد قفل البوابة على الخادم",
            subtitle = lockState.message
        )
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = style.bg),
        border = BorderStroke(1.dp, style.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_gate_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (lockState is OwnerGateLockUiState.Syncing) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = style.iconTint,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = style.iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = style.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = style.iconTint
                )
                Text(
                    text = style.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            when (lockState) {
                is OwnerGateLockUiState.Error,
                OwnerGateLockUiState.UnlockedOnServer -> {
                    TextButton(
                        onClick = onRetryLockGate,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("owner_gate_retry_lock_btn")
                    ) {
                        Text("تفعيل القفل", fontWeight = FontWeight.Bold)
                    }
                }
                OwnerGateLockUiState.LockedOnServer -> {
                    IconButton(
                        onClick = onRecheckGate,
                        modifier = Modifier.testTag("owner_gate_recheck_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "إعادة التحقق من حالة القفل",
                            tint = style.iconTint
                        )
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
internal fun LicenseStatBox(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LicenseGeneratorCard(
    signedInEmail: String?,
    selectedType: LicenseTypeOption,
    batchCount: Int,
    noteInput: String,
    isGenerating: Boolean,
    onSelectType: (LicenseTypeOption) -> Unit,
    onSelectBatchCount: (Int) -> Unit,
    onNoteChange: (String) -> Unit,
    onGenerate: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MamoGlassColors.BlueRoyal.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (batchCount > 1) "توليد دفعة مفاتيح ($batchCount)" else "توليد مفتاح ترخيص جديد",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                signedInEmail?.takeIf { it.isNotBlank() }?.let { ownerMail ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MamoGlassColors.BlueTint
                    ) {
                        Text(
                            text = ownerMail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MamoGlassColors.BlueRoyal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = "نوع الترخيص ومدته:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LicenseTypeOption.entries.forEach { option ->
                    FilterChip(
                        selected = selectedType == option,
                        onClick = { onSelectType(option) },
                        label = { Text(option.labelAr) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("license_type_chip_${option.name}")
                    )
                }
            }

            Text(
                text = "عدد المفاتيح في الدفعة:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                BATCH_COUNT_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = batchCount == preset,
                        onClick = { onSelectBatchCount(preset) },
                        label = { Text(if (preset == 1) "مفتاح واحد" else "$preset مفاتيح") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("batch_count_chip_$preset")
                    )
                }
            }

            OutlinedTextField(
                value = noteInput,
                onValueChange = onNoteChange,
                label = {
                    Text(if (batchCount > 1) "بادئة ملاحظة الدفعة (اختياري)" else "اسم الزبون / ملاحظة (اختياري)")
                },
                placeholder = { Text("مثال: متجر النور - حلب") },
                singleLine = true,
                enabled = !isGenerating,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_license_note_input")
            )

            Button(
                onClick = onGenerate,
                enabled = !isGenerating,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeroOrangeCta,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("generate_license_button")
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("جاري التوليد والحفظ...")
                } else {
                    Icon(
                        imageVector = Icons.Filled.AddCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (batchCount > 1) {
                            "توليد $batchCount مفاتيح (${selectedType.labelAr})"
                        } else {
                            "توليد مفتاح (${selectedType.labelAr})"
                        },
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun GeneratedBatchCard(
    batch: List<CloudLicenseRecord>,
    isCopied: Boolean,
    onCopyAll: () -> Unit,
    onShareAll: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepEmeraldAction.copy(alpha = 0.12f)),
        border = BorderStroke(1.5.dp, VibrantEmerald),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("generated_batch_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "تم توليد ${batch.size} مفاتيح جاهزة للتسليم (${batch.first().licenseType.labelAr}):",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = DeepEmeraldAction
            )
            batch.take(10).forEach { rec ->
                Text(
                    text = if (rec.note.isNotBlank()) "${rec.key}  •  ${rec.note}" else rec.key,
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        textDirection = TextDirection.Ltr
                    )
                )
            }
            if (batch.size > 10) {
                Text(
                    text = "و ${batch.size - 10} مفاتيح أخرى مضمنة عند النسخ أو المشاركة.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onCopyAll,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_batch_licenses_button")
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isCopied) "تم نسخ الكل" else "نسخ الكل")
                }
                Button(
                    onClick = onShareAll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeepEmeraldAction,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_batch_licenses_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("مشاركة الكل")
                }
            }
        }
    }
}

@Composable
internal fun SingleGeneratedLicenseCard(
    fresh: CloudLicenseRecord,
    isCopied: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepEmeraldAction.copy(alpha = 0.12f)),
        border = BorderStroke(1.5.dp, VibrantEmerald),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "جاهز للتسليم للزبون (${fresh.licenseType.labelAr}):",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = DeepEmeraldAction
            )
            Text(
                text = fresh.key,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    letterSpacing = 1.sp,
                    textDirection = TextDirection.Ltr
                ),
                modifier = Modifier.testTag("last_generated_license_key")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_generated_license_button")
                ) {
                    Icon(
                        imageVector = if (isCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isCopied) "تم النسخ" else "نسخ المفتاح")
                }
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DeepEmeraldAction,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_generated_license_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("إرسال للزبون")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LicenseFilterBar(
    searchQuery: String,
    filterMode: LicenseFilterMode,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LicenseFilterMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            label = { Text("بحث بالمفتاح أو اسم الزبون أو بصمة الجهاز") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("license_search_input")
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            LicenseFilterMode.entries.forEach { mode ->
                FilterChip(
                    selected = filterMode == mode,
                    onClick = { onFilterChange(mode) },
                    label = { Text(mode.label) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("license_filter_chip_${mode.name}")
                )
            }
        }
    }
}
