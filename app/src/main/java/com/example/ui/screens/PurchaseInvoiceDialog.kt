package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.ocr.OcrScanTarget
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.local.entity.SupplierEntity
import com.example.data.repository.NewPurchaseProductSpec
import com.example.data.repository.PurchaseLineInput
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.engine.ProfitEngine
import com.example.domain.model.CurrencyCode
import com.example.domain.model.PaymentMethodType
import com.example.domain.model.SupportedProductUnits
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.CurrencySwitchRow
import com.example.ui.components.DebtDueDateQuickRow
import com.example.ui.components.OfflineOcrScannerDialog
import com.example.ui.theme.LocalMamoColors
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPurchaseInvoiceDialog(
    products: List<ProductEntity>,
    categories: List<CategoryEntity>,
    suppliers: List<SupplierEntity>,
    exchangeRate: Double,
    onSearchProducts: (String) -> Unit,
    onFilterCategory: (String?) -> Unit = {},
    onFindExistingProduct: (suspend (String, String?) -> ProductEntity?)? = null,
    onAddSupplier: ((String, String?, String?, (SupplierEntity) -> Unit) -> Unit)? = null,
    onDeleteSupplier: ((String, () -> Unit) -> Unit)? = null,
    onConfirm: (List<PurchaseLineInput>, String?, String, CurrencyCode, PaymentMethodType, Double, Double, String?, Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    var selectedSupId by remember { mutableStateOf<String?>(suppliers.firstOrNull()?.id) }
    var supExpanded by remember { mutableStateOf(false) }
    var showAddSupplierDialog by remember { mutableStateOf(false) }
    var supplierToDelete by remember { mutableStateOf<SupplierEntity?>(null) }

    var selectedCatFilterId by remember { mutableStateOf<String?>(null) }
    var productSearch by remember { mutableStateOf("") }
    var scannedBarcodeHint by remember { mutableStateOf<String?>(null) }
    var selectedProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var exactDbMatch by remember { mutableStateOf<ProductEntity?>(null) }
    var dbLookupSettled by remember { mutableStateOf(true) }

    var qtyText by remember { mutableStateOf("10") }
    var costText by remember { mutableStateOf("1.0") }
    var curr by remember { mutableStateOf(CurrencyCode.USD) }

    var editSellPrices by remember { mutableStateOf(false) }
    var editRetailPriceText by remember { mutableStateOf("") }
    var editWholesalePriceText by remember { mutableStateOf("") }

    var showDefineMissingDialog by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }

    var method by remember { mutableStateOf(PaymentMethodType.CASH) }
    var paidText by remember { mutableStateOf("0") }
    var notesText by remember { mutableStateOf("") }
    var debtDueDateAt by remember { mutableStateOf<Long?>(null) }
    var ocrTarget by remember { mutableStateOf<OcrScanTarget?>(null) }

    val lines = remember { mutableStateListOf<PurchaseLineInput>() }
    val lineProductNames = remember { mutableStateMapOf<String, String>() }

    val selectedSupplier = suppliers.firstOrNull { it.id == selectedSupId }

    LaunchedEffect(productSearch, scannedBarcodeHint, products) {
        val q = productSearch.trim()
        val bc = scannedBarcodeHint?.trim()
        if (q.isBlank() && bc.isNullOrBlank()) {
            exactDbMatch = null
            dbLookupSettled = true
        } else {
            val localExact = products.firstOrNull { p ->
                val normSearch = NumberFormatter.normalizeArabicForSearch(q)
                (normSearch.isNotBlank() && NumberFormatter.normalizeArabicForSearch(p.name) == normSearch) ||
                    (!bc.isNullOrBlank() && p.barcode?.equals(bc, ignoreCase = true) == true) ||
                    (q.isNotBlank() && p.barcode?.equals(q, ignoreCase = true) == true)
            }
            if (localExact != null) {
                exactDbMatch = localExact
                if (selectedProduct == null) {
                    selectedProduct = localExact
                    editRetailPriceText = localExact.retailPrice.toString()
                    editWholesalePriceText = localExact.wholesalePrice.toString()
                }
                dbLookupSettled = true
            } else if (onFindExistingProduct != null) {
                dbLookupSettled = false
                val dbHit = onFindExistingProduct(q, bc)
                exactDbMatch = dbHit
                if (dbHit != null && selectedProduct == null) {
                    selectedProduct = dbHit
                    editRetailPriceText = dbHit.retailPrice.toString()
                    editWholesalePriceText = dbHit.wholesalePrice.toString()
                }
                dbLookupSettled = true
            } else {
                exactDbMatch = null
                dbLookupSettled = true
            }
        }
    }

    val isMissingInInventory = productSearch.isNotBlank() &&
        selectedProduct == null &&
        exactDbMatch == null &&
        dbLookupSettled &&
        lines.none {
            it.newProductSpec != null &&
                NumberFormatter.normalizeArabicForSearch(it.newProductSpec.name) ==
                NumberFormatter.normalizeArabicForSearch(productSearch)
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("فاتورة شراء جديدة") },
        text = {
            Column(
                modifier = Modifier
                    .height(470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { ocrTarget = OcrScanTarget.PURCHASE_INVOICE },
                    modifier = Modifier.fillMaxWidth().testTag("purchase_ocr_scan_btn")
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("قراءة فاتورة المورّد بالكاميرا (OCR محلي)")
                }

                // Supplier Selector + Quick Add / Delete Supplier
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExposedDropdownMenuBox(
                        expanded = supExpanded,
                        onExpandedChange = { supExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        val sName = selectedSupplier?.name ?: "مورد عام"
                        OutlinedTextField(
                            value = sName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("المورّد") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supExpanded) },
                            singleLine = true,
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("purchase_supplier_dropdown")
                        )
                        ExposedDropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("مورد عام (بدون سجل دين)") },
                                onClick = { selectedSupId = null; supExpanded = false }
                            )
                            suppliers.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.name) },
                                    onClick = { selectedSupId = s.id; supExpanded = false }
                                )
                            }
                        }
                    }

                    if (onAddSupplier != null) {
                        IconButton(
                            onClick = { showAddSupplierDialog = true },
                            modifier = Modifier.size(48.dp).testTag("purchase_add_supplier_btn")
                        ) {
                            Icon(
                                Icons.Filled.PersonAdd,
                                contentDescription = "إضافة مورّد جديد",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    if (onDeleteSupplier != null) {
                        IconButton(
                            onClick = { selectedSupplier?.let { supplierToDelete = it } },
                            enabled = selectedSupplier != null,
                            modifier = Modifier.size(48.dp).testTag("purchase_delete_supplier_btn")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "حذف المورّد المحدد",
                                tint = if (selectedSupplier != null) ext.loss else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            )
                        }
                    }
                }

                // Category Optional Filter Strip
                if (categories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCatFilterId == null,
                                onClick = {
                                    selectedCatFilterId = null
                                    onFilterCategory(null)
                                },
                                label = { Text("كل التصنيفات") }
                            )
                        }
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCatFilterId == cat.id,
                                onClick = {
                                    selectedCatFilterId = cat.id
                                    onFilterCategory(cat.id)
                                },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }

                // Product Search or Manual Name Entry + Barcode Camera Scan Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = productSearch,
                        onValueChange = { q ->
                            productSearch = q
                            scannedBarcodeHint = null
                            if (selectedProduct != null &&
                                NumberFormatter.normalizeArabicForSearch(selectedProduct!!.name) !=
                                NumberFormatter.normalizeArabicForSearch(q)
                            ) {
                                selectedProduct = null
                                editSellPrices = false
                            }
                            onSearchProducts(q)
                        },
                        label = { Text("اسم الصنف أو البحث بالباركود") },
                        placeholder = { Text("اكتب اسم المادة أو امسح الباركود...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (productSearch.isNotEmpty()) {
                                IconButton(onClick = {
                                    productSearch = ""
                                    scannedBarcodeHint = null
                                    selectedProduct = null
                                    editSellPrices = false
                                    onSearchProducts("")
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("purchase_product_search_input")
                    )

                    IconButton(
                        onClick = { showBarcodeScanner = true },
                        modifier = Modifier.size(48.dp).testTag("purchase_barcode_scan_btn")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود الصنف")
                    }
                }

                // Existing Inventory Products Picker List
                if (products.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(112.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(products, key = { it.id }) { p ->
                            val isSelected = selectedProduct?.id == p.id
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedProduct = p
                                        productSearch = p.name
                                        editRetailPriceText = p.retailPrice.toString()
                                        editWholesalePriceText = p.wholesalePrice.toString()
                                    }
                                    .testTag("purchase_picker_product_${p.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            p.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                        Text(
                                            "متوفر: ${NumberFormatter.formatNumber(p.quantity, 1)} ${p.retailUnit} • شراء: ${NumberFormatter.formatCurrency(p.purchasePrice, CurrencyCode.fromCode(p.purchaseCurrency))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!p.barcode.isNullOrBlank()) {
                                        Text(
                                            p.barcode,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Alert when typed item does not exist in inventory
                AnimatedVisibility(visible = isMissingInInventory) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.warningContainer,
                        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth().testTag("purchase_missing_product_alert")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = ext.warning, modifier = Modifier.size(18.dp))
                                Text(
                                    "تنبيه: هذه المادة «${productSearch.trim()}» غير موجودة في المخزون! يجب تعريفها وإضافتها إلى تصنيف اختياري أو تصنيف جديد.",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.warning
                                )
                            }
                            Button(
                                onClick = { showDefineMissingDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.warning),
                                modifier = Modifier.fillMaxWidth().testTag("purchase_define_missing_product_btn")
                            ) {
                                Icon(Icons.Filled.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تعريف المادة في المخزون وإضافتها للفاتورة")
                            }
                        }
                    }
                }

                // Purchase Qty & Cost Row
                CurrencySwitchRow(selected = curr, onSelect = { curr = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("الكمية") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("purchase_qty_input")
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("سعر الشراء") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("purchase_cost_input")
                    )
                }

                // Live Merge + Weighted Average Cost Preview + Optional Selling Price Edit for Existing Product
                selectedProduct?.let { prod ->
                    val addedQty = (qtyText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    val incomingCostOrig = (costText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    val prodPurchaseCurr = CurrencyCode.fromCode(prod.purchaseCurrency)
                    val existingCostUsd = CurrencyConverter.toUsd(prod.purchasePrice, prodPurchaseCurr, exchangeRate)
                    val incomingCostUsd = CurrencyConverter.toUsd(incomingCostOrig, curr, exchangeRate)
                    val newWacUsd = if (addedQty > 0.0) {
                        ProfitEngine.calculateWeightedAverageCostUsd(
                            currentQty = prod.quantity,
                            currentUnitCostUsd = existingCostUsd,
                            addedQty = addedQty,
                            addedUnitCostUsd = incomingCostUsd
                        )
                    } else existingCostUsd
                    val newWacInProdCurr = CurrencyConverter.fromUsd(newWacUsd, prodPurchaseCurr, exchangeRate)
                    val mergedQty = prod.quantity + addedQty
                    val priceChanged = abs(existingCostUsd - incomingCostUsd) > 0.0001

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (priceChanged) ext.warningContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, (if (priceChanged) ext.warning else MaterialTheme.colorScheme.secondary).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("purchase_wac_merge_preview")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.MergeType, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    "دمج الكمية ومتوسط التكلفة: ${prod.name}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "الكمية: ${NumberFormatter.formatNumber(prod.quantity, 1)} + ${NumberFormatter.formatNumber(addedQty, 1)} = ${NumberFormatter.formatNumber(mergedQty, 1)} ${prod.retailUnit}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "متوسط الشراء: ${NumberFormatter.formatCurrency(prod.purchasePrice, prodPurchaseCurr)} ← ${NumberFormatter.formatCurrency(newWacInProdCurr, prodPurchaseCurr)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("تعديل سعر البيع يدوياً (اختياري)", style = MaterialTheme.typography.labelMedium)
                                Switch(
                                    checked = editSellPrices,
                                    onCheckedChange = { checked ->
                                        editSellPrices = checked
                                        if (checked) {
                                            if (editRetailPriceText.isBlank()) editRetailPriceText = prod.retailPrice.toString()
                                            if (editWholesalePriceText.isBlank()) editWholesalePriceText = prod.wholesalePrice.toString()
                                        }
                                    },
                                    modifier = Modifier.testTag("purchase_edit_selling_price_switch")
                                )
                            }
                            AnimatedVisibility(visible = editSellPrices) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = editRetailPriceText,
                                        onValueChange = { editRetailPriceText = it },
                                        label = { Text("مفرق (${CurrencyCode.fromCode(prod.retailCurrency).symbolAr})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("purchase_edit_retail_price_input")
                                    )
                                    OutlinedTextField(
                                        value = editWholesalePriceText,
                                        onValueChange = { editWholesalePriceText = it },
                                        label = { Text("جملة (${CurrencyCode.fromCode(prod.wholesaleCurrency).symbolAr})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("purchase_edit_wholesale_price_input")
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val q = qtyText.toDoubleOrNull() ?: 0.0
                            val c = costText.toDoubleOrNull() ?: 0.0
                            if (q > 0.0) {
                                lineProductNames[prod.id] = prod.name
                                lines += PurchaseLineInput(
                                    productId = prod.id,
                                    quantity = q,
                                    unitCostOriginal = c,
                                    costCurrency = curr,
                                    updatedRetailPrice = if (editSellPrices) editRetailPriceText.toDoubleOrNull() else null,
                                    updatedRetailCurrency = if (editSellPrices) CurrencyCode.fromCode(prod.retailCurrency) else null,
                                    updatedWholesalePrice = if (editSellPrices) editWholesalePriceText.toDoubleOrNull() else null,
                                    updatedWholesaleCurrency = if (editSellPrices) CurrencyCode.fromCode(prod.wholesaleCurrency) else null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("purchase_add_line_btn")
                    ) { Text("+ إضافة البند للفاتورة (${lines.size})") }
                }

                if (lines.isNotEmpty()) {
                    HorizontalDivider()
                    Text("بنود فاتورة الشراء (${lines.size}):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    lines.forEachIndexed { idx, l ->
                        val name = l.newProductSpec?.name
                            ?: lineProductNames[l.productId]
                            ?: products.firstOrNull { it.id == l.productId }?.name.orEmpty()
                        val tag = if (l.newProductSpec != null) " [جديد في المخزون]" else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "• $name$tag: ${NumberFormatter.formatNumber(l.quantity, 1)} × ${l.unitCostOriginal} ${l.costCurrency.symbolAr}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { lines.removeAt(idx) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "إزالة البند", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = method == PaymentMethodType.CASH, onClick = { method = PaymentMethodType.CASH }, label = { Text("نقد") })
                    FilterChip(selected = method == PaymentMethodType.CREDIT, onClick = { method = PaymentMethodType.CREDIT }, label = { Text("آجل") })
                    FilterChip(selected = method == PaymentMethodType.PARTIAL, onClick = { method = PaymentMethodType.PARTIAL }, label = { Text("تقسيط / جزئي") })
                }
                if (method != PaymentMethodType.CASH) {
                    DebtDueDateQuickRow(
                        selectedDueDateAt = debtDueDateAt,
                        onSelectDueDateAt = { debtDueDateAt = it },
                        testTagPrefix = "purchase_debt_due"
                    )
                }
                if (method == PaymentMethodType.PARTIAL) {
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("المدفوع (${curr.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("ملاحظات / مرجع فاتورة المورّد") },
                    trailingIcon = {
                        IconButton(
                            onClick = { ocrTarget = OcrScanTarget.NOTES },
                            modifier = Modifier.testTag("purchase_notes_ocr_btn")
                        ) {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = "قراءة ملاحظة بالكاميرا (OCR محلي)")
                        }
                    },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("purchase_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (lines.isNotEmpty()) {
                        val supName = selectedSupplier?.name ?: "مورد عام"
                        onConfirm(
                            lines.toList(),
                            selectedSupId,
                            supName,
                            curr,
                            method,
                            paidText.toDoubleOrNull() ?: 0.0,
                            0.0,
                            notesText.trim().takeIf { it.isNotBlank() },
                            if (method != PaymentMethodType.CASH) debtDueDateAt else null
                        )
                    }
                },
                enabled = lines.isNotEmpty(),
                modifier = Modifier.testTag("purchase_save_invoice_btn")
            ) { Text("حفظ الفاتورة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                val clean = com.example.core.printing.QrCodeGenerator.extractLookupCode(code)
                scannedBarcodeHint = clean
                productSearch = clean
                selectedProduct = null
                onSearchProducts(clean)
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (showAddSupplierDialog && onAddSupplier != null) {
        var supName by remember { mutableStateOf("") }
        var supPhone by remember { mutableStateOf("") }
        var supAddr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSupplierDialog = false },
            title = { Text("إضافة مورّد سريع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = supName,
                        onValueChange = { supName = it },
                        label = { Text("اسم المورّد *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick_add_supplier_name_input")
                    )
                    OutlinedTextField(
                        value = supPhone,
                        onValueChange = { supPhone = it },
                        label = { Text("رقم الهاتف") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = supAddr,
                        onValueChange = { supAddr = it },
                        label = { Text("العنوان") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (supName.isNotBlank()) {
                            onAddSupplier(supName, supPhone, supAddr) { created ->
                                selectedSupId = created.id
                            }
                            showAddSupplierDialog = false
                        }
                    },
                    enabled = supName.isNotBlank(),
                    modifier = Modifier.testTag("quick_add_supplier_save_btn")
                ) { Text("حفظ واختيار") }
            },
            dismissButton = { TextButton(onClick = { showAddSupplierDialog = false }) { Text("إلغاء") } }
        )
    }

    supplierToDelete?.let { sup ->
        AlertDialog(
            onDismissRequest = { supplierToDelete = null },
            title = { Text("تأكيد حذف المورّد") },
            text = {
                Text(
                    "هل تريد حذف/أرشفة المورّد «${sup.name}» من القائمة؟ ستبقى فواتيره السابقة محفوظة في السجل. (ملاحظة: يُمنع الحذف تلقائياً إذا كان للمورّد دين مفتوح)."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSupplier?.invoke(sup.id) {
                            if (selectedSupId == sup.id) selectedSupId = null
                        }
                        supplierToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss),
                    modifier = Modifier.testTag("confirm_delete_supplier_btn")
                ) { Text("حذف المورّد") }
            },
            dismissButton = { TextButton(onClick = { supplierToDelete = null }) { Text("إلغاء") } }
        )
    }

    if (showDefineMissingDialog) {
        DefineMissingProductForPurchaseDialog(
            initialName = if (scannedBarcodeHint != null && productSearch == scannedBarcodeHint) "" else productSearch.trim(),
            initialBarcode = scannedBarcodeHint.orEmpty(),
            initialQtyText = qtyText,
            initialCostText = costText,
            initialCurrency = curr,
            initialSelectedCatId = selectedCatFilterId,
            categories = categories,
            onConfirm = { spec, parsedQty, parsedCost, lineCurr ->
                val newProdId = UUID.randomUUID().toString()
                lineProductNames[newProdId] = spec.name
                lines += PurchaseLineInput(
                    productId = newProdId,
                    quantity = parsedQty,
                    unitCostOriginal = parsedCost,
                    costCurrency = lineCurr,
                    newProductSpec = spec
                )
                productSearch = ""
                scannedBarcodeHint = null
                selectedProduct = null
                exactDbMatch = null
                onSearchProducts("")
                showDefineMissingDialog = false
            },
            onDismiss = { showDefineMissingDialog = false }
        )
    }

    ocrTarget?.let { activeTarget ->
        OfflineOcrScannerDialog(
            target = activeTarget,
            onApplyResult = { parsed, _ ->
                if (activeTarget == OcrScanTarget.PURCHASE_INVOICE) {
                    parsed.suggestedCurrency?.let { curr = it }
                    parsed.suggestedQuantity?.let { qtyText = it.toString() }
                    (parsed.suggestedPurchasePrice ?: parsed.suggestedRetailPrice)?.let { costText = it.toString() }
                    val queryHint = parsed.suggestedTitle ?: parsed.suggestedBarcode ?: parsed.suggestedSku
                    parsed.suggestedBarcode?.let { scannedBarcodeHint = it }
                    if (!queryHint.isNullOrBlank()) {
                        productSearch = queryHint
                        selectedProduct = null
                        onSearchProducts(queryHint)
                    }
                }
                val summary = parsed.suggestedNotes.ifBlank { parsed.normalizedText }
                if (summary.isNotBlank()) {
                    notesText = if (notesText.isBlank()) summary else "$notesText | $summary"
                }
                ocrTarget = null
            },
            onDismiss = { ocrTarget = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefineMissingProductForPurchaseDialog(
    initialName: String,
    initialBarcode: String,
    initialQtyText: String,
    initialCostText: String,
    initialCurrency: CurrencyCode,
    initialSelectedCatId: String?,
    categories: List<CategoryEntity>,
    onConfirm: (NewPurchaseProductSpec, Double, Double, CurrencyCode) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var barcode by remember { mutableStateOf(initialBarcode) }
    var useNewCategory by remember { mutableStateOf(categories.isEmpty()) }
    var selectedCatId by remember { mutableStateOf(initialSelectedCatId ?: categories.firstOrNull()?.id) }
    var newCategoryName by remember { mutableStateOf("") }
    var catExpanded by remember { mutableStateOf(false) }

    var retailUnit by remember { mutableStateOf("قطعة") }
    var qtyText by remember { mutableStateOf(initialQtyText.ifBlank { "1" }) }
    var costText by remember { mutableStateOf(initialCostText.ifBlank { "1.0" }) }
    var costCurr by remember { mutableStateOf(initialCurrency) }

    val suggestedRetail = remember(initialCostText) {
        val c = initialCostText.toDoubleOrNull() ?: 0.0
        if (c > 0.0) String.format(Locale.US, "%.2f", c * 1.25) else ""
    }
    var retailPriceText by remember { mutableStateOf(suggestedRetail) }
    var wholesalePriceText by remember { mutableStateOf(suggestedRetail) }
    var minAlertText by remember { mutableStateOf("5") }
    var showBarcodeScanner by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعريف مادة جديدة في المخزون") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الصنف الجديد *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("define_product_name_input")
                )
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("الباركود (اختياري)") },
                    trailingIcon = {
                        IconButton(onClick = { showBarcodeScanner = true }) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("define_product_barcode_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !useNewCategory,
                        onClick = { useNewCategory = false },
                        enabled = categories.isNotEmpty(),
                        label = { Text("تصنيف حالي (اختياري)") }
                    )
                    FilterChip(
                        selected = useNewCategory,
                        onClick = { useNewCategory = true },
                        label = { Text("+ تصنيف جديد") },
                        modifier = Modifier.testTag("define_product_new_category_chip")
                    )
                }

                if (!useNewCategory && categories.isNotEmpty()) {
                    ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                        val cName = categories.firstOrNull { it.id == selectedCatId }?.name ?: "عام (افتراضي)"
                        OutlinedTextField(
                            value = cName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("التصنيف") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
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
                } else {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        label = { Text("اسم التصنيف الجديد *") },
                        placeholder = { Text("مثال: عدد كهربائية، مستلزمات...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("define_product_new_category_input")
                    )
                }

                UnitSelectorField(
                    label = "وحدة البيع",
                    value = retailUnit,
                    presetUnits = SupportedProductUnits.RETAIL_UNITS,
                    secondaryPresetUnits = SupportedProductUnits.WHOLESALE_UNITS,
                    testTagPrefix = "define_product_unit",
                    onValueChange = { retailUnit = it },
                    modifier = Modifier.fillMaxWidth()
                )

                CurrencySwitchRow(selected = costCurr, onSelect = { costCurr = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("الكمية المشتراة *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("سعر الشراء (${costCurr.symbolAr})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retailPriceText,
                        onValueChange = { retailPriceText = it },
                        label = { Text("سعر البيع مفرق (${costCurr.symbolAr}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("define_product_retail_price_input")
                    )
                    OutlinedTextField(
                        value = wholesalePriceText,
                        onValueChange = { wholesalePriceText = it },
                        label = { Text("سعر الجملة (اختياري)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("define_product_wholesale_price_input")
                    )
                }

                OutlinedTextField(
                    value = minAlertText,
                    onValueChange = { minAlertText = it },
                    label = { Text("الحد الأدنى للتنبيه في المخزون") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("define_product_min_alert_input")
                )
            }
        },
        confirmButton = {
            val parsedQty = qtyText.toDoubleOrNull() ?: 0.0
            val parsedCost = costText.toDoubleOrNull() ?: 0.0
            val parsedRetail = retailPriceText.toDoubleOrNull() ?: 0.0
            val validCat = !useNewCategory || newCategoryName.isNotBlank()
            Button(
                onClick = {
                    val spec = NewPurchaseProductSpec(
                        name = name.trim(),
                        barcode = barcode.trim().takeIf { it.isNotBlank() },
                        categoryId = if (useNewCategory) null else selectedCatId,
                        newCategoryName = if (useNewCategory) newCategoryName.trim() else null,
                        retailUnit = retailUnit.ifBlank { "قطعة" },
                        retailPrice = parsedRetail,
                        retailCurrency = costCurr,
                        wholesalePrice = wholesalePriceText.toDoubleOrNull() ?: parsedRetail,
                        wholesaleCurrency = costCurr,
                        minAlertQuantity = minAlertText.toDoubleOrNull() ?: 5.0
                    )
                    onConfirm(spec, parsedQty, parsedCost, costCurr)
                },
                enabled = name.isNotBlank() && parsedQty > 0.0 && validCat,
                modifier = Modifier.testTag("define_product_confirm_btn")
            ) { Text("تعريف وإضافة للفاتورة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = {
                barcode = com.example.core.printing.QrCodeGenerator.extractLookupCode(it)
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }
}
