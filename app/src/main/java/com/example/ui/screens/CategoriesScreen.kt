package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.SalePriceMode
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MamoCategoryVisuals
import com.example.ui.theme.DeepEmeraldAction
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.LocalSeasonalThemeSpec
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.PosUiState

@Composable
fun CategoriesScreen(
    uiState: PosUiState,
    prefs: AppPreferences,
    activeCategoryId: String?,
    onSelectCategoryId: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onBarcodeScanned: (String) -> Unit,
    onDisplayCurrencyChange: (CurrencyCode) -> Unit,
    onAddProductToCart: (ProductEntity, Int) -> Unit,
    onLoadMoreProducts: () -> Unit = {},
    onOpenCart: () -> Unit = {}
) {
    val ext = LocalMamoColors.current
    val seasonalSpec = LocalSeasonalThemeSpec.current
    var categoryFilterQuery by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }

    val canvasBrush = if (seasonalSpec.isSeasonalActive) {
        Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd))
    } else {
        Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd))
    }

    if (activeCategoryId == null) {
        val displayedCategories = remember(uiState.categories, categoryFilterQuery) {
            val q = categoryFilterQuery.trim()
            if (q.isBlank()) uiState.categories
            else uiState.categories.filter { it.name.contains(q, ignoreCase = true) }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBrush)
                .testTag("categories_grid_screen")
        ) {
            // Pill Search Bar matching mockup
            OutlinedTextField(
                value = categoryFilterQuery,
                onValueChange = { categoryFilterQuery = it },
                placeholder = {
                    Text(
                        "ابحث عن أي منتج أو قسم...",
                        color = Color(0xFF64748B),
                        fontSize = 13.5.sp
                    )
                },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = "بحث", tint = Color(0xFF16A34A))
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (categoryFilterQuery.isNotEmpty()) {
                            IconButton(onClick = { categoryFilterQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "مسح", tint = Color(0xFF475569))
                            }
                        }
                        IconButton(onClick = { showScanner = true }) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "باركود", tint = Color(0xFF062027))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = VibrantEmerald,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color(0xFF0B2228),
                    unfocusedTextColor = Color(0xFF0B2228)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("categories_search_input")
            )

            // Header row: "الأقسام" + green Grid icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = VibrantEmerald.copy(alpha = 0.16f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.GridView,
                                contentDescription = null,
                                tint = VibrantEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "الأقسام",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ext.darkElevated,
                    border = BorderStroke(1.dp, ext.darkBorder)
                ) {
                    Text(
                        text = "${NumberFormatter.formatNumber(displayedCategories.size.toDouble(), 0, prefs.digitStyle)} قسم",
                        color = Color(0xFFA7F3D0),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            if (displayedCategories.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Filled.GridView,
                        title = "لا توجد أقسام مطابقة",
                        subtitle = "جرّب كلمة بحث مختلفة أو أضف قسماً جديداً من شاشة المخزون."
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("categories_grid_list"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(displayedCategories, key = { _, cat -> cat.id }) { idx, cat ->
                        val count = uiState.categoryCounts[cat.id] ?: 0
                        CategoryImageTileCard(
                            category = cat,
                            index = idx,
                            itemCount = count,
                            digitStyle = prefs.digitStyle,
                            onClick = { onSelectCategoryId(cat.id) }
                        )
                    }
                }
            }
        }
    } else {
        CategoryProductsStoreView(
            uiState = uiState,
            prefs = prefs,
            categoryId = activeCategoryId,
            onBackToCategories = { onSelectCategoryId(null) },
            onSearchChange = onSearchChange,
            onOpenScanner = { showScanner = true },
            onDisplayCurrencyChange = onDisplayCurrencyChange,
            onAddProductToCart = onAddProductToCart,
            onLoadMoreProducts = onLoadMoreProducts,
            onOpenCart = onOpenCart
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                onBarcodeScanned(code)
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun CategoryImageTileCard(
    category: CategoryEntity,
    index: Int,
    itemCount: Int,
    digitStyle: com.example.domain.model.DigitStyle,
    onClick: () -> Unit
) {
    val ext = LocalMamoColors.current
    val visual = remember(category.name, index) {
        MamoCategoryVisuals.resolve(category.name, index)
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF08242C),
        border = BorderStroke(1.2.dp, ext.darkBorder),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("category_tile_${category.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(114.dp)
            ) {
                Image(
                    painter = painterResource(id = visual.imageRes),
                    contentDescription = category.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color(0xFF062027).copy(alpha = 0.55f)
                                )
                            )
                        )
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF062027).copy(alpha = 0.82f),
                    border = BorderStroke(0.8.dp, VibrantEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${NumberFormatter.formatNumber(itemCount.toDouble(), 0, digitStyle)} صنف",
                        color = Color(0xFFA7F3D0),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF082730))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = VibrantEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = category.name,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = VibrantEmerald,
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "فتح ${category.name}",
                            tint = Color(0xFF052014),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryProductsStoreView(
    uiState: PosUiState,
    prefs: AppPreferences,
    categoryId: String,
    onBackToCategories: () -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onDisplayCurrencyChange: (CurrencyCode) -> Unit,
    onAddProductToCart: (ProductEntity, Int) -> Unit,
    onLoadMoreProducts: () -> Unit,
    onOpenCart: () -> Unit
) {
    BackHandler(onBack = onBackToCategories)

    val ext = LocalMamoColors.current
    val categoryIndex = uiState.categories.indexOfFirst { it.id == categoryId }.coerceAtLeast(0)
    val category = uiState.categories.getOrNull(categoryIndex)
    val categoryName = category?.name ?: "الأدوات"
    val visual = remember(categoryName, categoryIndex) {
        MamoCategoryVisuals.resolve(categoryName, categoryIndex)
    }

    var selectedSubFilterIdx by remember(categoryId) { mutableIntStateOf(0) }
    var sortByPriceAsc by remember { mutableStateOf(false) }
    val pendingQtyByProduct = remember { mutableStateMapOf<String, Int>() }

    val subFilterChips = remember(visual) {
        listOf("الكل") + visual.subFilters
    }

    val products = remember(
        uiState.filteredProducts,
        categoryId,
        selectedSubFilterIdx,
        sortByPriceAsc
    ) {
        val base = uiState.filteredProducts.filter { it.categoryId == categoryId || categoryId.isBlank() }
        val filtered = if (selectedSubFilterIdx <= 0) {
            base
        } else {
            val kw = subFilterChips.getOrNull(selectedSubFilterIdx).orEmpty().trim()
            val narrowed = base.filter { p ->
                p.name.contains(kw.take(4), ignoreCase = true) ||
                    p.retailUnit.contains(kw, ignoreCase = true)
            }
            narrowed.ifEmpty { base }
        }
        if (sortByPriceAsc) {
            filtered.sortedBy {
                CurrencyConverter.toUsd(
                    it.retailPrice,
                    CurrencyCode.fromCode(it.retailCurrency),
                    uiState.currentExchangeRate
                )
            }
        } else {
            filtered
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ext.darkCanvasStart, ext.darkCanvasEnd)))
            .testTag("category_products_store_view")
    ) {
        // Dark Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBackToCategories,
                    modifier = Modifier.testTag("category_store_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "العودة للأقسام",
                        tint = Color.White
                    )
                }
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = VibrantEmerald,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = categoryName,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${NumberFormatter.formatNumber(products.size.toDouble(), 0, prefs.digitStyle)} منتج متاح",
                        color = Color(0xFF9FB9B0),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            // Currency pill toggle
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CurrencyPillChip(
                    label = "$",
                    selected = uiState.displayCurrency == CurrencyCode.USD,
                    onClick = { onDisplayCurrencyChange(CurrencyCode.USD) }
                )
                CurrencyPillChip(
                    label = "ل.س",
                    selected = uiState.displayCurrency == CurrencyCode.SYP,
                    onClick = { onDisplayCurrencyChange(CurrencyCode.SYP) }
                )
            }
        }

        // White Pill Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text("ابحث في $categoryName...", color = Color(0xFF64748B), fontSize = 13.sp)
            },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = "بحث", tint = Color(0xFF16A34A))
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "مسح", tint = Color(0xFF475569))
                        }
                    }
                    IconButton(
                        onClick = onOpenScanner,
                        modifier = Modifier.testTag("category_store_barcode_btn")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود", tint = Color(0xFF062027))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = VibrantEmerald,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color(0xFF0B2228),
                unfocusedTextColor = Color(0xFF0B2228)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .testTag("category_store_search_input")
        )

        Spacer(Modifier.height(10.dp))

        // Scrollable 2-Column Store Content
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Hero Category Banner spanning 2 columns
            item(span = { GridItemSpan(2) }, key = "cat_hero_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF092831),
                    border = BorderStroke(1.dp, ext.darkBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(144.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = visual.bannerRes),
                            contentDescription = categoryName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xFF062027).copy(alpha = 0.90f),
                                            Color(0xFF062027).copy(alpha = 0.60f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = categoryName,
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = visual.bannerSubtitle,
                                color = Color(0xFFCFFAFE),
                                fontSize = 12.sp,
                                maxLines = 2
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = HeroOrangeCta,
                                modifier = Modifier.clip(RoundedCornerShape(999.dp))
                            ) {
                                Text(
                                    text = "تسوق الآن  ‹",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Sub-filter icon chips row
            item(span = { GridItemSpan(2) }, key = "cat_subfilters") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    itemsIndexed(subFilterChips) { idx, chipLabel ->
                        val active = selectedSubFilterIdx == idx
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) VibrantEmerald else ext.darkElevated,
                            border = BorderStroke(1.dp, if (active) VibrantEmerald else ext.darkBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedSubFilterIdx = idx }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (idx == 0) visual.icon else Icons.Filled.Build,
                                    contentDescription = null,
                                    tint = if (active) Color(0xFF042013) else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = chipLabel,
                                    color = if (active) Color(0xFF042013) else Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Sort / Filter bar matching Screenshot #8
            item(span = { GridItemSpan(2) }, key = "cat_sort_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ext.darkElevated,
                        border = BorderStroke(1.dp, ext.darkBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { sortByPriceAsc = !sortByPriceAsc }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.SwapVert, contentDescription = null, tint = VibrantEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (sortByPriceAsc) "الترتيب: الأقل سعراً" else "الترتيب: الأكثر مبيعاً",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ext.darkElevated,
                        border = BorderStroke(1.dp, ext.darkBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedSubFilterIdx = 0; onSearchChange("") }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.FilterList, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("تصفية", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (products.isEmpty()) {
                item(span = { GridItemSpan(2) }, key = "cat_empty") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        EmptyStateView(
                            icon = Icons.Filled.ShoppingCart,
                            title = "لا توجد منتجات في $categoryName",
                            subtitle = "أضف منتجات لهذا التصنيف من شاشة إدارة المخزون أو اختر تصنيفاً آخر."
                        )
                    }
                }
            } else {
                itemsIndexed(products, key = { _, p -> p.id }) { idx, prod ->
                    val qtyWanted = pendingQtyByProduct[prod.id] ?: 1
                    val inCartQty = uiState.cart.firstOrNull { it.productId == prod.id }?.quantity ?: 0.0
                    val isWholesale = uiState.salePriceMode == SalePriceMode.WHOLESALE
                    val price = if (isWholesale) prod.wholesalePrice else prod.retailPrice
                    val priceCurr = CurrencyCode.fromCode(if (isWholesale) prod.wholesaleCurrency else prod.retailCurrency)
                    val dispPrice = CurrencyConverter.convert(price, priceCurr, uiState.displayCurrency, uiState.currentExchangeRate)

                    StoreProductGridCard(
                        product = prod,
                        displayPrice = NumberFormatter.formatCurrency(dispPrice, uiState.displayCurrency, prefs.digitStyle),
                        qtyWanted = qtyWanted,
                        inCartQty = inCartQty,
                        showBestSellerBadge = idx < 2 && prod.quantity > 0.0,
                        digitStyle = prefs.digitStyle,
                        onDecrementQty = {
                            if (qtyWanted > 1) pendingQtyByProduct[prod.id] = qtyWanted - 1
                        },
                        onIncrementQty = {
                            pendingQtyByProduct[prod.id] = qtyWanted + 1
                        },
                        onAddToCart = {
                            onAddProductToCart(prod, qtyWanted)
                            pendingQtyByProduct[prod.id] = 1
                        }
                    )
                }

                if (uiState.hasMorePosProducts) {
                    item(span = { GridItemSpan(2) }, key = "cat_load_more") {
                        OutlinedButton(
                            onClick = onLoadMoreProducts,
                            border = BorderStroke(1.dp, VibrantEmerald),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تحميل المزيد من الأصناف", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Sticky Dark Bottom Cart Bar when items are in Cart
        AnimatedVisibility(visible = uiState.cart.isNotEmpty()) {
            Surface(
                color = ext.bottomNavBg,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, ext.darkBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "السلة (${uiState.cart.size} أصناف)",
                            color = Color(0xFFB6D1C8),
                            fontSize = 11.5.sp
                        )
                        Text(
                            text = NumberFormatter.formatCurrency(uiState.totalInDisplayCurrency, uiState.displayCurrency, prefs.digitStyle),
                            color = VibrantEmerald,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp
                        )
                    }
                    Button(
                        onClick = onOpenCart,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = HeroOrangeCta),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("category_store_go_cart_btn")
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("عرض السلة وإتمام الشراء", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreProductGridCard(
    product: ProductEntity,
    displayPrice: String,
    qtyWanted: Int,
    inCartQty: Double,
    showBestSellerBadge: Boolean,
    digitStyle: com.example.domain.model.DigitStyle,
    onDecrementQty: () -> Unit,
    onIncrementQty: () -> Unit,
    onAddToCart: () -> Unit
) {
    val outOfStock = product.quantity <= 0.0
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = if (inCartQty > 0.0) 2.dp else 1.dp,
            color = if (inCartQty > 0.0) VibrantEmerald else Color(0xFFE2E8F0)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (outOfStock) 0.55f else 1f)
            .testTag("cat_prod_card_${product.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                if (!product.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUri,
                        contentDescription = product.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(4.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = product.name,
                        tint = Color(0xFF0A2922).copy(alpha = 0.4f),
                        modifier = Modifier.size(40.dp)
                    )
                }

                if (showBestSellerBadge) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = DeepEmeraldAction,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = "الأكثر مبيعاً",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (inCartQty > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = "بالسلة ${NumberFormatter.formatNumber(inCartQty, 0, digitStyle)}",
                            color = DeepEmeraldAction,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = product.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF0B2228),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = displayPrice,
                    color = DeepEmeraldAction,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.5.sp,
                    maxLines = 1
                )
                Text(
                    text = if (outOfStock) "نفد" else "${NumberFormatter.formatNumber(product.quantity, 0, digitStyle)} ${product.retailUnit}",
                    color = if (outOfStock) Color(0xFFDC2626) else Color(0xFF64748B),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Stepper + Full-Width Orange/Green Add CTA matching Screenshot #8 without width cramping
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "الكمية:",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFFF1F5F9),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !outOfStock) { onDecrementQty() }
                                .testTag("cat_prod_qty_minus_${product.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "إنقاص", tint = Color(0xFF334155), modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = NumberFormatter.formatNumber(qtyWanted.toDouble(), 0, digitStyle),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color(0xFF0B2228),
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !outOfStock) { onIncrementQty() }
                                .testTag("cat_prod_qty_plus_${product.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "زيادة", tint = DeepEmeraldAction, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            Button(
                onClick = onAddToCart,
                enabled = !outOfStock,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (showBestSellerBadge) HeroOrangeCta else DeepEmeraldAction,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .testTag("cat_prod_add_${product.id}")
            ) {
                Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (outOfStock) "غير متوفر" else "إضافة للسلة",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CurrencyPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) VibrantEmerald else Color(0xFF0D343E),
        border = BorderStroke(1.dp, if (selected) VibrantEmerald else Color(0xFF184D5B)),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF042013) else Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
