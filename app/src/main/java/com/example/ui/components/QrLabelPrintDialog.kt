package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.printing.QrCodeGenerator
import com.example.core.printing.QrLabelPrintItem
import com.example.ui.theme.ExecutiveCharcoal
import com.example.ui.theme.ExecutiveGold

/**
 * Print/preview dialog for internal product & shelf QR stickers.
 * Contains ONLY store title, product name, QR graphic, and immutable internalCode (NO PRICE).
 */
@Composable
fun QrLabelPrintDialog(
    initialItems: List<QrLabelPrintItem>,
    storeName: String,
    onPrintThermal: (List<QrLabelPrintItem>) -> Unit,
    onExportA4Pdf: (List<QrLabelPrintItem>) -> Unit,
    onDismiss: () -> Unit
) {
    var items by remember(initialItems) {
        mutableStateOf(
            initialItems.filter { it.internalCode.isNotBlank() }
                .map { it.copy(copies = it.copies.coerceIn(1, 50)) }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.QrCode2, contentDescription = null, tint = ExecutiveGold)
                Text("طباعة ملصقات QR (اسم + كود فقط)", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "$storeName — لا يُطبع السعر داخل الملصق أو كود QR حتى يبقى صالحاً عند تغيّر الأسعار.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                if (items.isEmpty()) {
                    Text("لا توجد أصناف صالحة للطباعة.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 330.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(items, key = { idx, it -> "${it.internalCode}_$idx" }) { idx, item ->
                            val qrBmp = remember(item.internalCode) {
                                QrCodeGenerator.generateQrBitmap(item.internalCode, 180).asImageBitmap()
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        bitmap = qrBmp,
                                        contentDescription = "QR ${item.internalCode}",
                                        modifier = Modifier
                                            .size(64.dp)
                                            .background(Color.White, RoundedCornerShape(6.dp))
                                            .padding(3.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = item.productName,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.internalCode,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                items = items.mapIndexed { i, cur ->
                                                    if (i == idx) cur.copy(copies = (cur.copies - 1).coerceAtLeast(1)) else cur
                                                }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "إنقاص النسخ")
                                        }
                                        Text(
                                            text = item.copies.toString(),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                items = items.mapIndexed { i, cur ->
                                                    if (i == idx) cur.copy(copies = (cur.copies + 1).coerceAtMost(50)) else cur
                                                }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "زيادة النسخ")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onPrintThermal(items)
                            onDismiss()
                        },
                        enabled = items.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = ExecutiveCharcoal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_print_thermal_btn")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = ExecutiveGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("طباعة حراري", color = Color.White, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onExportA4Pdf(items)
                            onDismiss()
                        },
                        enabled = items.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("qr_print_a4_pdf_btn")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ملصقات A4 PDF", fontSize = 12.sp)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) { Text("إغلاق") }
            }
        }
    )
}
