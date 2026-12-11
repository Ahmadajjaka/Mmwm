package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.ocr.NormalizedCropRect
import com.example.core.ocr.OcrScanTarget
import com.example.domain.model.CurrencyCode
import com.example.ui.theme.LocalMamoColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

private enum class CropDragMode {
    NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE_BOX
}

data class EditableOcrFieldsState(
    val title: String = "",
    val sku: String = "",
    val barcode: String = "",
    val quantity: String = "",
    val unit: String = "",
    val purchasePrice: String = "",
    val retailPrice: String = "",
    val expenseAmount: String = "",
    val currency: CurrencyCode? = null,
    val orderedText: String = "",
    val confidencePercent: Int? = null,
    val barcodeFromPixels: Boolean = false,
    val usingHighAccuracyModel: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OcrCropAndRotateStage(
    bitmap: Bitmap,
    cropRect: NormalizedCropRect,
    enhanceContrast: Boolean,
    isProcessing: Boolean,
    onCropRectChange: (NormalizedCropRect) -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onToggleEnhance: (Boolean) -> Unit,
    onRunRecognition: () -> Unit,
    onRetake: () -> Unit
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val accent = MaterialTheme.colorScheme.secondary
    val density = LocalDensity.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "اسحب زوايا الإطار لتحديد النص المطلوب قصّه أو دوّر الصورة قبل القراءة:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(205.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0E1722)),
            contentAlignment = Alignment.Center
        ) {
            val containerW = with(density) { maxWidth.toPx() }
            val containerH = with(density) { maxHeight.toPx() }
            val bmpW = bitmap.width.toFloat().coerceAtLeast(1f)
            val bmpH = bitmap.height.toFloat().coerceAtLeast(1f)
            val fitScale = min(containerW / bmpW, containerH / bmpH)
            val drawW = bmpW * fitScale
            val drawH = bmpH * fitScale
            val offsetX = (containerW - drawW) / 2f
            val offsetY = (containerH - drawH) / 2f

            Image(
                bitmap = imageBitmap,
                contentDescription = "معاينة الصورة قبل القص",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            var activeDragMode by remember { mutableStateOf(CropDragMode.NONE) }
            val currentNorm = cropRect.normalized()

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(drawW, drawH, offsetX, offsetY, cropRect) {
                        val handleRadiusPx = 34.dp.toPx()
                        detectDragGestures(
                            onDragStart = { start ->
                                val c = cropRect.normalized()
                                val lPx = offsetX + c.left * drawW
                                val tPx = offsetY + c.top * drawH
                                val rPx = offsetX + c.right * drawW
                                val bPx = offsetY + c.bottom * drawH
                                val dTL = hypot(start.x - lPx, start.y - tPx)
                                val dTR = hypot(start.x - rPx, start.y - tPx)
                                val dBL = hypot(start.x - lPx, start.y - bPx)
                                val dBR = hypot(start.x - rPx, start.y - bPx)
                                val minDist = minOf(dTL, dTR, dBL, dBR)
                                activeDragMode = when {
                                    minDist <= handleRadiusPx && minDist == dTL -> CropDragMode.TOP_LEFT
                                    minDist <= handleRadiusPx && minDist == dTR -> CropDragMode.TOP_RIGHT
                                    minDist <= handleRadiusPx && minDist == dBL -> CropDragMode.BOTTOM_LEFT
                                    minDist <= handleRadiusPx && minDist == dBR -> CropDragMode.BOTTOM_RIGHT
                                    start.x in lPx..rPx && start.y in tPx..bPx -> CropDragMode.MOVE_BOX
                                    else -> CropDragMode.NONE
                                }
                            },
                            onDragEnd = { activeDragMode = CropDragMode.NONE },
                            onDragCancel = { activeDragMode = CropDragMode.NONE },
                            onDrag = { change, dragAmount ->
                                if (activeDragMode == CropDragMode.NONE || drawW <= 1f || drawH <= 1f) return@detectDragGestures
                                change.consume()
                                val dx = dragAmount.x / drawW
                                val dy = dragAmount.y / drawH
                                val c = cropRect.normalized()
                                val minSpan = 0.12f
                                val updated = when (activeDragMode) {
                                    CropDragMode.TOP_LEFT -> c.copy(
                                        left = (c.left + dx).coerceIn(0f, c.right - minSpan),
                                        top = (c.top + dy).coerceIn(0f, c.bottom - minSpan)
                                    )
                                    CropDragMode.TOP_RIGHT -> c.copy(
                                        right = (c.right + dx).coerceIn(c.left + minSpan, 1f),
                                        top = (c.top + dy).coerceIn(0f, c.bottom - minSpan)
                                    )
                                    CropDragMode.BOTTOM_LEFT -> c.copy(
                                        left = (c.left + dx).coerceIn(0f, c.right - minSpan),
                                        bottom = (c.bottom + dy).coerceIn(c.top + minSpan, 1f)
                                    )
                                    CropDragMode.BOTTOM_RIGHT -> c.copy(
                                        right = (c.right + dx).coerceIn(c.left + minSpan, 1f),
                                        bottom = (c.bottom + dy).coerceIn(c.top + minSpan, 1f)
                                    )
                                    CropDragMode.MOVE_BOX -> {
                                        val wNorm = c.right - c.left
                                        val hNorm = c.bottom - c.top
                                        val newLeft = (c.left + dx).coerceIn(0f, 1f - wNorm)
                                        val newTop = (c.top + dy).coerceIn(0f, 1f - hNorm)
                                        NormalizedCropRect(newLeft, newTop, newLeft + wNorm, newTop + hNorm)
                                    }
                                    CropDragMode.NONE -> c
                                }
                                onCropRectChange(updated)
                            }
                        )
                    }
            ) {
                val leftPx = offsetX + currentNorm.left * drawW
                val topPx = offsetY + currentNorm.top * drawH
                val rightPx = offsetX + currentNorm.right * drawW
                val bottomPx = offsetY + currentNorm.bottom * drawH
                val boxW = (rightPx - leftPx).coerceAtLeast(1f)
                val boxH = (bottomPx - topPx).coerceAtLeast(1f)

                val scrimColor = Color.Black.copy(alpha = 0.52f)
                // Darken outside crop box in 4 clean rectangles
                drawRect(scrimColor, Offset.Zero, Size(size.width, topPx))
                drawRect(scrimColor, Offset(0f, bottomPx), Size(size.width, (size.height - bottomPx).coerceAtLeast(0f)))
                drawRect(scrimColor, Offset(0f, topPx), Size(leftPx.coerceAtLeast(0f), boxH))
                drawRect(scrimColor, Offset(rightPx, topPx), Size((size.width - rightPx).coerceAtLeast(0f), boxH))

                // Rule-of-thirds interior lines
                val gridColor = Color.White.copy(alpha = 0.35f)
                for (i in 1..2) {
                    val x = leftPx + (boxW * i / 3f)
                    val y = topPx + (boxH * i / 3f)
                    drawLine(gridColor, Offset(x, topPx), Offset(x, bottomPx), strokeWidth = 1.dp.toPx())
                    drawLine(gridColor, Offset(leftPx, y), Offset(rightPx, y), strokeWidth = 1.dp.toPx())
                }

                // Crop rectangle border
                drawRect(
                    color = accent,
                    topLeft = Offset(leftPx, topPx),
                    size = Size(boxW, boxH),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Corner handles
                val handleR = 8.dp.toPx()
                listOf(
                    Offset(leftPx, topPx),
                    Offset(rightPx, topPx),
                    Offset(leftPx, bottomPx),
                    Offset(rightPx, bottomPx)
                ).forEach { corner ->
                    drawCircle(color = Color.White, radius = handleR, center = corner)
                    drawCircle(color = accent, radius = handleR * 0.65f, center = corner)
                }
            }

            if (isProcessing) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("جارٍ تحسين الصورة واستخراج النصوص...")
                    }
                }
            }
        }

        // Rotation & quick crop preset bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                enabled = !isProcessing,
                onClick = onRotateLeft,
                modifier = Modifier.weight(1f).testTag("ocr_rotate_left_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("تدوير يسار")
            }
            OutlinedButton(
                enabled = !isProcessing,
                onClick = onRotateRight,
                modifier = Modifier.weight(1f).testTag("ocr_rotate_right_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("تدوير يمين")
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = cropRect.isFullFrame,
                onClick = { onCropRectChange(NormalizedCropRect.FULL) },
                label = { Text("كامل الصورة") },
                modifier = Modifier.testTag("ocr_crop_preset_full")
            )
            FilterChip(
                selected = abs(cropRect.left - NormalizedCropRect.RECEIPT_STRIP.left) < 0.02f &&
                    abs(cropRect.top - NormalizedCropRect.RECEIPT_STRIP.top) < 0.02f,
                onClick = { onCropRectChange(NormalizedCropRect.RECEIPT_STRIP) },
                label = { Text("إطار فاتورة") },
                modifier = Modifier.testTag("ocr_crop_preset_receipt")
            )
            FilterChip(
                selected = abs(cropRect.left - NormalizedCropRect.PRODUCT_LABEL.left) < 0.02f &&
                    abs(cropRect.top - NormalizedCropRect.PRODUCT_LABEL.top) < 0.02f,
                onClick = { onCropRectChange(NormalizedCropRect.PRODUCT_LABEL) },
                label = { Text("ملصق صنف") },
                modifier = Modifier.testTag("ocr_crop_preset_label")
            )
            FilterChip(
                selected = enhanceContrast,
                onClick = { onToggleEnhance(!enhanceContrast) },
                leadingIcon = { Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("إزالة الظلال") },
                modifier = Modifier.testTag("ocr_enhance_toggle")
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                enabled = !isProcessing,
                onClick = onRetake,
                modifier = Modifier.weight(1f).testTag("ocr_retake_btn")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("صورة أخرى")
            }
            Button(
                enabled = !isProcessing,
                onClick = onRunRecognition,
                modifier = Modifier.weight(1.4f).testTag("ocr_scan_cropped_btn")
            ) {
                Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("قراءة النص بدقة")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OcrStructuredReviewStage(
    target: OcrScanTarget,
    fields: EditableOcrFieldsState,
    canRecrop: Boolean,
    onFieldsChange: (EditableOcrFieldsState) -> Unit,
    onReparseFromOrderedText: () -> Unit,
    onRecrop: () -> Unit,
    onRetake: () -> Unit
) {
    val mamoColors = LocalMamoColors.current
    val confidence = fields.confidencePercent

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Quality & Pixel-Barcode Summary Bar
        if (confidence != null || fields.barcodeFromPixels || fields.usingHighAccuracyModel) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("ocr_confidence_banner")
            ) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (confidence != null) {
                        val (label, bg, fg) = when {
                            confidence >= 78 -> Triple("دقة القراءة: $confidence% (ممتاز)", mamoColors.profitContainer, mamoColors.profit)
                            confidence >= 55 -> Triple("دقة القراءة: $confidence% (جيد)", mamoColors.warningContainer, mamoColors.warning)
                            else -> Triple("دقة القراءة: $confidence% (راجع الحقول)", mamoColors.lossContainer, mamoColors.loss)
                        }
                        Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Verified, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                                Text(label, color = fg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (fields.barcodeFromPixels) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                Text(
                                    "تم مسح الباركود بصرياً",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (fields.usingHighAccuracyModel) {
                        Surface(color = mamoColors.profitContainer, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = mamoColors.profit, modifier = Modifier.size(14.dp))
                                Text(
                                    "محرك عالي الدقة",
                                    color = mamoColors.profit,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Structured Editable Fields tailored to Scan Target
        if (target != OcrScanTarget.NOTES) {
            Text(
                text = "الحقول المنظمة (قابلة للتعديل المباشر)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        when (target) {
            OcrScanTarget.PRODUCT -> {
                OutlinedTextField(
                    value = fields.title,
                    onValueChange = { onFieldsChange(fields.copy(title = it)) },
                    label = { Text("اسم الصنف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ocr_field_title")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = fields.barcode,
                        onValueChange = { onFieldsChange(fields.copy(barcode = it)) },
                        label = { Text("الباركود") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1.3f).testTag("ocr_field_barcode")
                    )
                    OutlinedTextField(
                        value = fields.sku,
                        onValueChange = { onFieldsChange(fields.copy(sku = it)) },
                        label = { Text("الكود SKU") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ocr_field_sku")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = fields.quantity,
                        onValueChange = { onFieldsChange(fields.copy(quantity = it)) },
                        label = { Text("الكمية") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("ocr_field_quantity")
                    )
                    OutlinedTextField(
                        value = fields.unit,
                        onValueChange = { onFieldsChange(fields.copy(unit = it)) },
                        label = { Text("الوحدة") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("ocr_field_unit")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = fields.purchasePrice,
                        onValueChange = { onFieldsChange(fields.copy(purchasePrice = it)) },
                        label = { Text("سعر الشراء") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("ocr_field_purchase_price")
                    )
                    OutlinedTextField(
                        value = fields.retailPrice,
                        onValueChange = { onFieldsChange(fields.copy(retailPrice = it)) },
                        label = { Text("سعر المبيع") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("ocr_field_retail_price")
                    )
                }
                CurrencySelectionChipRow(
                    selected = fields.currency,
                    onSelect = { onFieldsChange(fields.copy(currency = it)) }
                )
            }

            OcrScanTarget.PURCHASE_INVOICE -> {
                OutlinedTextField(
                    value = fields.title,
                    onValueChange = { onFieldsChange(fields.copy(title = it)) },
                    label = { Text("اسم الصنف / البيان") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ocr_field_title")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = fields.quantity,
                        onValueChange = { onFieldsChange(fields.copy(quantity = it)) },
                        label = { Text("الكمية") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("ocr_field_quantity")
                    )
                    OutlinedTextField(
                        value = fields.purchasePrice,
                        onValueChange = { onFieldsChange(fields.copy(purchasePrice = it)) },
                        label = { Text("التكلفة الإفرادية") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.2f).testTag("ocr_field_purchase_price")
                    )
                }
                OutlinedTextField(
                    value = fields.barcode,
                    onValueChange = { onFieldsChange(fields.copy(barcode = it)) },
                    label = { Text("الباركود (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ocr_field_barcode")
                )
                CurrencySelectionChipRow(
                    selected = fields.currency,
                    onSelect = { onFieldsChange(fields.copy(currency = it)) }
                )
            }

            OcrScanTarget.EXPENSE -> {
                OutlinedTextField(
                    value = fields.title,
                    onValueChange = { onFieldsChange(fields.copy(title = it)) },
                    label = { Text("عنوان / بيان المصروف") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ocr_field_title")
                )
                OutlinedTextField(
                    value = fields.expenseAmount,
                    onValueChange = { onFieldsChange(fields.copy(expenseAmount = it)) },
                    label = { Text("المبلغ الإجمالي") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("ocr_field_expense_amount")
                )
                CurrencySelectionChipRow(
                    selected = fields.currency,
                    onSelect = { onFieldsChange(fields.copy(currency = it)) }
                )
            }

            OcrScanTarget.NOTES -> {
                if (fields.barcode.isNotBlank() || fields.currency != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (fields.barcode.isNotBlank()) {
                            StatusPill(
                                label = "باركود: ${fields.barcode}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        fields.currency?.let {
                            StatusPill(
                                label = "العملة: ${it.symbolAr}",
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Cleanly formatted multi-line ordered text section
        OutlinedTextField(
            value = fields.orderedText,
            onValueChange = { onFieldsChange(fields.copy(orderedText = it)) },
            label = { Text("النص المنسق المرتب (قابل للتعديل)") },
            minLines = 3,
            maxLines = 7,
            modifier = Modifier.fillMaxWidth().testTag("ocr_extracted_text_input")
        )

        if (target != OcrScanTarget.NOTES) {
            OutlinedButton(
                onClick = onReparseFromOrderedText,
                modifier = Modifier.fillMaxWidth().testTag("ocr_reparse_from_text_btn")
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("إعادة استخراج الحقول من النص المعدّل")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (canRecrop) {
                OutlinedButton(
                    onClick = onRecrop,
                    modifier = Modifier.weight(1f).testTag("ocr_recrop_btn")
                ) {
                    Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تعديل القص")
                }
            }
            OutlinedButton(
                onClick = onRetake,
                modifier = Modifier.weight(1f).testTag("ocr_retake_btn")
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("صورة أخرى")
            }
        }
    }
}

@Composable
private fun CurrencySelectionChipRow(
    selected: CurrencyCode?,
    onSelect: (CurrencyCode?) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "العملة:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FilterChip(
            selected = selected == CurrencyCode.USD,
            onClick = { onSelect(if (selected == CurrencyCode.USD) null else CurrencyCode.USD) },
            label = { Text("دولار ($)") },
            modifier = Modifier.testTag("ocr_currency_usd_chip")
        )
        FilterChip(
            selected = selected == CurrencyCode.SYP,
            onClick = { onSelect(if (selected == CurrencyCode.SYP) null else CurrencyCode.SYP) },
            label = { Text("ليرة سورية") },
            modifier = Modifier.testTag("ocr_currency_syp_chip")
        )
    }
}
