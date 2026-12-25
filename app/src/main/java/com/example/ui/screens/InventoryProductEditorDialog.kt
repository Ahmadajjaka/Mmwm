package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.core.images.OptimizedImageResult
import com.example.core.images.ProductImageOptimizer
import com.example.core.images.WhiteBgStrength
import com.example.core.ocr.OcrScanTarget
import com.example.core.printing.QrCodeGenerator
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.LocalPriceSuggestion
import com.example.domain.engine.LocalPriceSuggestionEngine
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SupportedProductUnits
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProductEditorDialog(
    initial: ProductEntity?,
    categories: List<CategoryEntity>,
    rate: Double,
    prefs: AppPreferences,
    onSave: (ProductEntity, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onPrintPriceLabel: ((ProductEntity) -> Unit)? = null,
    referenceProducts: List<ProductEntity> = emptyList()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalMamoColors.current
    val isNew = initial == null
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val existingSku = remember(initial?.id) { initial?.sku ?: "" }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var selectedCatId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id.orEmpty()) }
    var catExpanded by remember { mutableStateOf(false) }
    var retailUnit by remember { mutableStateOf(initial?.retailUnit ?: "قطعة") }
    var wholesaleUnit by remember { mutableStateOf(initial?.wholesaleUnit ?: "كرتونة") }
    var unitsPerWholesale by remember { mutableStateOf((initial?.unitsPerWholesale ?: 1.0).toString()) }
    var purchasePrice by remember { mutableStateOf((initial?.purchasePrice ?: 0.0).toString()) }
    var purchaseCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.purchaseCurrency ?: "USD")) }
    var retailPrice by remember { mutableStateOf((initial?.retailPrice ?: 0.0).toString()) }
    var retailCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.retailCurrency ?: "USD")) }
    var wholesalePrice by remember { mutableStateOf((initial?.wholesalePrice ?: 0.0).toString()) }
    var wholesaleCurrency by remember { mutableStateOf(CurrencyCode.fromCode(initial?.wholesaleCurrency ?: "USD")) }
    var profitPctText by remember {
        val costUsd = CurrencyConverter.toUsd(initial?.purchasePrice ?: 0.0, purchaseCurrency, rate)
        val sellUsd = CurrencyConverter.toUsd(initial?.retailPrice ?: 0.0, retailCurrency, rate)
        val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
        mutableStateOf(if (costUsd > 0) String.format(Locale.US, "%.1f", pct) else "25")
    }
    var qty by remember { mutableStateOf((initial?.quantity ?: 0.0).toString()) }
    var minAlert by remember { mutableStateOf((initial?.minAlertQuantity ?: prefs.lowStockThreshold).toString()) }
    var imageUri by remember { mutableStateOf(initial?.imageUri) }
    var rawImageSourceUri by remember { mutableStateOf(initial?.imageUri) }
    var enableWhiteBg by remember { mutableStateOf(true) }
    var whiteBgStrength by remember { mutableStateOf(WhiteBgStrength.BALANCED) }
    var isOptimizingImage by remember { mutableStateOf(false) }
    var optimizedStats by remember { mutableStateOf<OptimizedImageResult?>(null) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var showScanner by remember { mutableStateOf(false) }
    var showOcrScanner by remember { mutableStateOf(false) }
    var aiSuggestion by remember { mutableStateOf<LocalPriceSuggestion?>(null) }
    var selectedAiTierId by remember { mutableStateOf("BALANCED") }
    var aiPriceNotice by remember { mutableStateOf<String?>(null) }

    fun recomputeAiSuggestion() {
        val costVal = purchasePrice.toDoubleOrNull() ?: 0.0
        if (costVal <= 0.0) {
            aiSuggestion = null
            aiPriceNotice = "أدخل سعر الشراء أولاً ليقترح الذكاء المحلي سعر المبيع والجملة."
            return
        }
        val catName = categories.firstOrNull { it.id == selectedCatId }?.name.orEmpty()
        val result = LocalPriceSuggestionEngine.suggestPrices(
            productName = name,
            categoryId = selectedCatId,
            categoryName = catName,
            purchasePrice = costVal,
            purchaseCurrency = purchaseCurrency,
            retailCurrency = retailCurrency,
            wholesaleCurrency = wholesaleCurrency,
            exchangeRate = rate,
            referenceProducts = referenceProducts,
            profitFormulaMode = prefs.profitFormulaMode,
            excludeProductId = initial?.id
        )
        aiSuggestion = result
        selectedAiTierId = result?.recommendedTierId ?: "BALANCED"
        aiPriceNotice = null
    }

    fun formatCleanPrice(value: Double, currency: CurrencyCode): String {
        return when (currency) {
            CurrencyCode.SYP -> String.format(Locale.US, "%.0f", value)
            CurrencyCode.USD -> String.format(Locale.US, "%.2f", value)
        }
    }

    fun runImageOptimization(
        source: Uri,
        applyWybg: Boolean = enableWhiteBg,
        strength: WhiteBgStrength = whiteBgStrength
    ) {
        scope.launch {
            isOptimizingImage = true
            imageError = null
            ProductImageOptimizer.optimizeFromUri(
                context = context,
                sourceUri = source,
                applyWhiteBg = applyWybg,
                strength = strength
            ).onSuccess { res ->
                imageUri = res.fileUri
                optimizedStats = res
            }.onFailure { err ->
                imageError = err.localizedMessage ?: "تعذر معالجة الصورة"
            }
            isOptimizingImage = false
        }
    }

    val fallbackDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            rawImageSourceUri = uri.toString()
            runImageOptimization(uri, enableWhiteBg, whiteBgStrength)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            rawImageSourceUri = uri.toString()
            runImageOptimization(uri, enableWhiteBg, whiteBgStrength)
        }
    }

    fun launchImagePicker() {
        try {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: Throwable) {
            try {
                fallbackDocPicker.launch(arrayOf("image/*"))
            } catch (err: Throwable) {
                imageError = err.localizedMessage ?: "تعذر فتح معرض الصور على هذا الجهاز"
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ext.darkCanvasStart
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "إغلاق",
                                tint = Color.White
                            )
                        }
                        Text(
                            text = if (isNew) "إضافة منتج" else "تعديل الصنف",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VibrantEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, VibrantEmerald.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = prefs.storeName.ifBlank { "خردوات المامو" },
                            color = Color(0xFFDCE5FF),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.5.dp, VibrantEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(132.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = !isOptimizingImage) { launchImagePicker() }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    when {
                                        isOptimizingImage -> CircularProgressIndicator(
                                            color = DeepEmeraldAction,
                                            modifier = Modifier.size(32.dp),
                                            strokeWidth = 3.dp
                                        )
                                        !imageUri.isNullOrBlank() -> AsyncImage(
                                            model = imageUri,
                                            contentDescription = "معاينة صورة الصنف",
                                            contentScale = ContentScale.Fit,
                                            onError = {
                                                imageError = "تعذر عرض الصورة المحفوظة — اضغط لتغييرها"
                                            },
                                            modifier = Modifier.fillMaxSize().padding(8.dp)
                                        )
                                        else -> Icon(
                                            imageVector = Icons.Filled.Build,
                                            contentDescription = null,
                                            tint = Color(0xFF0A35E8).copy(alpha = 0.38f),
                                            modifier = Modifier.size(46.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = DeepEmeraldAction,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (imageUri != null) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFDC2626),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                imageUri = null
                                                rawImageSourceUri = null
                                                optimizedStats = null
                                            }
                                    ) {
                                        Text("إزالة", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ext.darkElevated,
                            border = BorderStroke(1.5.dp, VibrantEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(132.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = !isOptimizingImage) {
                                    launchImagePicker()
                                }
                                .testTag("product_pick_image_btn")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = null,
                                    tint = VibrantEmerald,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (imageUri == null) "اضغط لإضافة صورة" else "تغيير الصورة",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "أو اختر من معرض الصور",
                                    color = Color(0xFF9AAAD8),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ext.darkElevated,
                        border = BorderStroke(1.dp, ext.darkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        tint = VibrantEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            "خلفية بيضاء نقية (WhiteBG)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            "إزالة الخلفية وضغط WebP تلقائياً",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF9AAAD8)
                                        )
                                    }
                                }
                                Switch(
                                    checked = enableWhiteBg,
                                    onCheckedChange = { checked ->
                                        enableWhiteBg = checked
                                        rawImageSourceUri?.let { srcStr ->
                                            runImageOptimization(Uri.parse(srcStr), checked, whiteBgStrength)
                                        }
                                    },
                                    modifier = Modifier.testTag("product_wybg_switch")
                                )
                            }

                            if (enableWhiteBg) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    WhiteBgStrength.entries.forEach { st ->
                                        val selected = whiteBgStrength == st
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                whiteBgStrength = st
                                                rawImageSourceUri?.let { srcStr ->
                                                    runImageOptimization(Uri.parse(srcStr), enableWhiteBg, st)
                                                }
                                            },
                                            label = { Text(st.labelAr, style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = DeepEmeraldAction,
                                                selectedLabelColor = Color.White,
                                                containerColor = ext.darkCanvasStart,
                                                labelColor = Color(0xFFCBD5E1)
                                            )
                                        )
                                    }
                                }
                            }

                            optimizedStats?.let { stats ->
                                val origKb = (stats.originalBytes / 1024.0).coerceAtLeast(1.0)
                                val compKb = (stats.compressedBytes / 1024.0).coerceAtLeast(1.0)
                                StatusPill(
                                    label = "WebP مضغوطة: ${String.format(Locale.US, "%.0f", origKb)} → ${String.format(Locale.US, "%.0f", compKb)} KB (-${stats.savedPercent}%)",
                                    containerColor = DeepEmeraldAction,
                                    contentColor = Color.White,
                                    modifier = Modifier.testTag("product_webp_stats_pill")
                                )
                            }
                            imageError?.let { err ->
                                Text(err, color = Color(0xFFFCA5A5), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = DeepEmeraldAction, modifier = Modifier.size(18.dp))
                                Text("اسم المنتج *", fontWeight = FontWeight.ExtraBold, color = Color(0xFF12183A), style = MaterialTheme.typography.titleSmall)
                            }
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = { Text("مثال: دريل 12 فولت") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.GridView, contentDescription = null, tint = DeepEmeraldAction, modifier = Modifier.size(18.dp))
                                Text("القسم", fontWeight = FontWeight.ExtraBold, color = Color(0xFF12183A), style = MaterialTheme.typography.titleSmall)
                            }
                            ExposedDropdownMenuBox(
                                expanded = catExpanded,
                                onExpandedChange = { catExpanded = it }
                            ) {
                                val catName = categories.firstOrNull { it.id == selectedCatId }?.name ?: "اختر القسم"
                                OutlinedTextField(
                                    value = catName,
                                    onValueChange = {},
                                    readOnly = true,
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                                )
                                ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                                    categories.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(cat.name) },
                                            onClick = { selectedCatId = cat.id; catExpanded = false }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "الأسعار (الشراء • المبيع • الجملة)",
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF12183A),
                                style = MaterialTheme.typography.titleSmall
                            )
                            CurrencySwitchRow(
                                selected = retailCurrency,
                                onSelect = { newCurr ->
                                    purchaseCurrency = newCurr
                                    retailCurrency = newCurr
                                    wholesaleCurrency = newCurr
                                    if (aiSuggestion != null) {
                                        recomputeAiSuggestion()
                                    }
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = purchasePrice,
                                    onValueChange = {
                                        purchasePrice = it
                                        val cost = it.toDoubleOrNull() ?: 0.0
                                        val pct = profitPctText.toDoubleOrNull() ?: 0.0
                                        if (cost > 0.0) {
                                            val costInRetail = CurrencyConverter.convert(cost, purchaseCurrency, retailCurrency, rate)
                                            val calcSell = ProfitEngine.calculateSellFromPercent(costInRetail, pct, prefs.profitFormulaMode)
                                            retailPrice = formatCleanPrice(calcSell, retailCurrency)
                                        }
                                        if (aiSuggestion != null) {
                                            recomputeAiSuggestion()
                                        }
                                    },
                                    label = { Text("الشراء", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_purchase_price_input")
                                )
                                OutlinedTextField(
                                    value = retailPrice,
                                    onValueChange = {
                                        retailPrice = it
                                        val sell = it.toDoubleOrNull() ?: 0.0
                                        val costUsd = CurrencyConverter.toUsd(purchasePrice.toDoubleOrNull() ?: 0.0, purchaseCurrency, rate)
                                        val sellUsd = CurrencyConverter.toUsd(sell, retailCurrency, rate)
                                        if (costUsd > 0.0) {
                                            val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
                                            profitPctText = String.format(Locale.US, "%.1f", pct)
                                        }
                                    },
                                    label = { Text("المبيع", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_retail_price_input")
                                )
                                OutlinedTextField(
                                    value = wholesalePrice,
                                    onValueChange = { wholesalePrice = it },
                                    label = { Text("الجملة", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_wholesale_price_input")
                                )
                            }

                            // On-device Local AI Pricing Assistant
                            OutlinedButton(
                                onClick = { recomputeAiSuggestion() },
                                border = BorderStroke(1.2.dp, DeepEmeraldAction.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color(0xFFECFDF5),
                                    contentColor = DeepEmeraldAction
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("product_ai_suggest_price_btn")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("اقتراح المبيع والجملة (ذكاء محلي)", fontWeight = FontWeight.Bold)
                            }

                            aiPriceNotice?.let { notice ->
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("product_ai_price_notice")
                                )
                            }

                            aiSuggestion?.let { suggestion ->
                                val activeTier = suggestion.tiers.firstOrNull { it.id == selectedAiTierId }
                                    ?: suggestion.recommended
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = BorderStroke(1.dp, DeepEmeraldAction.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("product_ai_suggestion_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = suggestion.sourceLabelAr,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color(0xFF065F46),
                                                modifier = Modifier.weight(1f)
                                            )
                                            StatusPill(
                                                label = suggestion.confidenceLabelAr,
                                                containerColor = DeepEmeraldAction,
                                                contentColor = Color.White
                                            )
                                        }
                                        Text(
                                            text = suggestion.reasonAr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF334155)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            suggestion.tiers.forEach { tier ->
                                                val selected = tier.id == activeTier.id
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = { selectedAiTierId = tier.id },
                                                    label = {
                                                        Text(
                                                            tier.labelAr,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1
                                                        )
                                                    },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = DeepEmeraldAction,
                                                        selectedLabelColor = Color.White
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("product_ai_tier_${tier.id.lowercase(Locale.US)}")
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color.White,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text("المبيع المقترح", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                                                    Text(
                                                        "${formatCleanPrice(activeTier.retailPrice, retailCurrency)} ${retailCurrency.symbolAr}",
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF12183A)
                                                    )
                                                    Text(
                                                        "ربح ${String.format(Locale.US, "%.1f", activeTier.retailMarginPercent)}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = DeepEmeraldAction
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color.White,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text("الجملة المقترح", style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B))
                                                    Text(
                                                        "${formatCleanPrice(activeTier.wholesalePrice, wholesaleCurrency)} ${wholesaleCurrency.symbolAr}",
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color(0xFF12183A)
                                                    )
                                                    Text(
                                                        "ربح ${String.format(Locale.US, "%.1f", activeTier.wholesaleMarginPercent)}%",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = HeroOrangeCta
                                                    )
                                                }
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                retailPrice = formatCleanPrice(activeTier.retailPrice, retailCurrency)
                                                wholesalePrice = formatCleanPrice(activeTier.wholesalePrice, wholesaleCurrency)
                                                profitPctText = String.format(Locale.US, "%.1f", activeTier.retailMarginPercent)
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = DeepEmeraldAction,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("product_ai_apply_price_btn")
                                        ) {
                                            Text("تطبيق الأسعار المقترحة", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = qty,
                                    onValueChange = { qty = it },
                                    label = { Text("الكمية ($retailUnit)", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_qty_input")
                                )
                                OutlinedTextField(
                                    value = profitPctText,
                                    onValueChange = {
                                        profitPctText = it
                                        val pct = it.toDoubleOrNull() ?: 0.0
                                        val costInRetail = CurrencyConverter.convert(
                                            purchasePrice.toDoubleOrNull() ?: 0.0,
                                            purchaseCurrency,
                                            retailCurrency,
                                            rate
                                        )
                                        val calcSell = ProfitEngine.calculateSellFromPercent(costInRetail, pct, prefs.profitFormulaMode)
                                        retailPrice = formatCleanPrice(calcSell, retailCurrency)
                                    },
                                    label = { Text("الربح %", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("product_profit_pct_input")
                                )
                                OutlinedTextField(
                                    value = minAlert,
                                    onValueChange = { minAlert = it },
                                    label = { Text("التنبيه", maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { showOcrScanner = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("product_ocr_scan_btn")
                            ) {
                                Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("قراءة ملصق أو فاتورة الصنف بالكاميرا (OCR محلي)")
                            }

                            if (!isNew && !initial?.internalCode.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFECFDF5),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "الكود الداخلي الثابت (QR): ${initial?.internalCode}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepEmeraldAction,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            if (!isNew && initial != null && onPrintPriceLabel != null) {
                                OutlinedButton(
                                    onClick = { onPrintPriceLabel(initial) },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("product_print_price_label_btn")
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("طباعة ملصق باركود وسعر (حراري)", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedTextField(
                                value = barcode,
                                onValueChange = { barcode = it },
                                label = { Text("الباركود (اختياري)") },
                                trailingIcon = {
                                    IconButton(onClick = { showScanner = true }) {
                                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح")
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("product_barcode_input")
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UnitSelectorField(
                                    label = "وحدة المفرق",
                                    value = retailUnit,
                                    presetUnits = SupportedProductUnits.RETAIL_UNITS,
                                    secondaryPresetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                                    testTagPrefix = "product_retail_unit",
                                    onValueChange = { retailUnit = it },
                                    modifier = Modifier.weight(1f)
                                )
                                UnitSelectorField(
                                    label = "وحدة الجملة",
                                    value = wholesaleUnit,
                                    presetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                                    secondaryPresetUnits = SupportedProductUnits.RETAIL_UNITS,
                                    testTagPrefix = "product_wholesale_unit",
                                    onValueChange = { wholesaleUnit = it },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = unitsPerWholesale,
                                onValueChange = { unitsPerWholesale = it },
                                label = { Text("عدد ($retailUnit) في ($wholesaleUnit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }

                Surface(
                    color = ext.darkCanvasStart,
                    border = BorderStroke(1.dp, ext.darkBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = !isOptimizingImage,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeroOrangeCta,
                                contentColor = Color.White
                            ),
                            onClick = {
                                val entity = ProductEntity(
                                    id = initial?.id ?: UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    sku = existingSku.trim().ifBlank { "PRD-${System.currentTimeMillis()}" },
                                    barcode = barcode.trim().takeIf { it.isNotBlank() },
                                    categoryId = selectedCatId,
                                    imageUri = imageUri,
                                    retailUnit = retailUnit.ifBlank { "قطعة" },
                                    wholesaleUnit = wholesaleUnit.ifBlank { "كرتونة" },
                                    unitsPerWholesale = unitsPerWholesale.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.0,
                                    purchasePrice = purchasePrice.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    purchaseCurrency = purchaseCurrency.code,
                                    wholesalePrice = wholesalePrice.toDoubleOrNull()?.coerceAtLeast(0.0)
                                        ?: (retailPrice.toDoubleOrNull() ?: 0.0),
                                    wholesaleCurrency = wholesaleCurrency.code,
                                    retailPrice = retailPrice.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    retailCurrency = retailCurrency.code,
                                    quantity = qty.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    minAlertQuantity = minAlert.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0,
                                    createdBy = initial?.createdBy ?: "ADMIN"
                                )
                                onSave(entity, isNew)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("product_save_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("حفظ المنتج", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }

                        Text(
                            text = "${prefs.storeName.ifBlank { "خردوات المامو" }} • كل ما تحتاجه لأعمالك",
                            color = Color(0xFF9AAAD8),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = {
                barcode = QrCodeGenerator.extractLookupCode(it)
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showOcrScanner) {
        OfflineOcrScannerDialog(
            target = OcrScanTarget.PRODUCT,
            onApplyResult = { parsed, sourceUri ->
                parsed.suggestedTitle?.takeIf { it.isNotBlank() }?.let { name = it }
                parsed.suggestedBarcode?.takeIf { it.isNotBlank() }?.let { barcode = it }
                parsed.suggestedQuantity?.let { qty = it.toString() }
                parsed.suggestedCurrency?.let { detectedCurr ->
                    purchaseCurrency = detectedCurr
                    retailCurrency = detectedCurr
                    wholesaleCurrency = detectedCurr
                }
                parsed.suggestedUnit?.let { unit ->
                    if (unit in SupportedProductUnits.WHOLESALE_UNITS) {
                        wholesaleUnit = unit
                    } else {
                        retailUnit = unit
                    }
                }
                parsed.suggestedPurchasePrice?.let { costVal ->
                    purchasePrice = costVal.toString()
                }
                parsed.suggestedRetailPrice?.let { sellVal ->
                    retailPrice = sellVal.toString()
                    if (wholesalePrice.toDoubleOrNull() == 0.0) {
                        wholesalePrice = sellVal.toString()
                    }
                    val costUsd = CurrencyConverter.toUsd(purchasePrice.toDoubleOrNull() ?: 0.0, purchaseCurrency, rate)
                    val sellUsd = CurrencyConverter.toUsd(sellVal, retailCurrency, rate)
                    if (costUsd > 0.0) {
                        val pct = ProfitEngine.calculateProfitPercent(costUsd, sellUsd, prefs.profitFormulaMode)
                        profitPctText = String.format(Locale.US, "%.1f", pct)
                    }
                }
                if (imageUri == null && sourceUri != null) {
                    rawImageSourceUri = sourceUri.toString()
                    runImageOptimization(sourceUri, enableWhiteBg, whiteBgStrength)
                }
                showOcrScanner = false
            },
            onDismiss = { showOcrScanner = false }
        )
    }
}
