package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.AnalyzedImportRow
import com.example.domain.model.BulkImportField
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DuplicateHandlingAction
import com.example.domain.model.ImportRowStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ColumnMappingDropdown(
    field: BulkImportField,
    headers: List<String>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = selectedIndex?.let { idx ->
        headers.getOrNull(idx)?.let { "${idx + 1}. $it" }
    } ?: "غير مطابق (تجاهل)"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(if (field.isRequired) "${field.labelAr} *" else field.labelAr) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("غير مطابق (تجاهل)") },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            headers.forEachIndexed { idx, header ->
                DropdownMenuItem(
                    text = { Text("${idx + 1}. $header") },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
internal fun AnalyzedImportRowCard(
    row: AnalyzedImportRow,
    defaultDuplicateAction: DuplicateHandlingAction,
    prefs: AppPreferences,
    showDuplicateControls: Boolean,
    onSelectDuplicateAction: (DuplicateHandlingAction) -> Unit
) {
    val ext = LocalMamoColors.current
    val (container, content, label) = when (row.status) {
        ImportRowStatus.VALID -> Triple(ext.profitContainer, ext.profit, "صالح")
        ImportRowStatus.DUPLICATE -> Triple(ext.warningContainer, ext.warning, "مكرر")
        ImportRowStatus.ERROR -> Triple(ext.lossContainer, ext.loss, "خطأ")
    }
    val curr = row.rowCurrency ?: CurrencyCode.USD

    Card(
        modifier = Modifier.fillMaxWidth().testTag("bulk_row_card_${row.rowNumber}"),
        border = BorderStroke(1.dp, content.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "#${row.rowNumber} • ${row.name.ifBlank { "(بدون اسم)" }}",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StatusPill(label = label, containerColor = container, contentColor = content)
            }

            Text(
                "التصنيف: ${row.categoryNameDisplay} • الوحدة: ${row.unit} • الكمية: ${NumberFormatter.formatNumber(row.quantity, 0, prefs.digitStyle)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                "شراء: ${NumberFormatter.formatCurrency(row.purchasePrice, curr, prefs.digitStyle)} | مفرق: ${NumberFormatter.formatCurrency(row.retailPrice, curr, prefs.digitStyle)} | جملة: ${NumberFormatter.formatCurrency(row.wholesalePrice, curr, prefs.digitStyle)}",
                style = MaterialTheme.typography.labelMedium
            )

            if (!row.supplierName.isNullOrBlank()) {
                Text(
                    "المورد: ${row.supplierName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (row.status == ImportRowStatus.DUPLICATE) {
                Text(
                    "سبب التكرار: ${row.duplicateReason.labelAr}${row.matchedProductName?.let { " («$it»)" }.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.warning
                )
                if (showDuplicateControls) {
                    val activeAction = row.duplicateActionOverride ?: defaultDuplicateAction
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DuplicateHandlingAction.entries.forEach { act ->
                            FilterChip(
                                selected = activeAction == act,
                                onClick = { onSelectDuplicateAction(act) },
                                label = { Text(act.labelAr) },
                                modifier = Modifier.testTag("row_${row.rowNumber}_dup_${act.name}")
                            )
                        }
                    }
                }
            }

            if (row.status == ImportRowStatus.ERROR && row.errorReasons.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ext.loss, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        row.errorReasons.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.loss
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatMiniPill(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = container,
        modifier = modifier
    ) {
        Text(
            text = text,
            color = content,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
