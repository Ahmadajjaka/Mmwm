package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ProductEntity
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.CurrencyConverter
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.domain.model.UserRole
import com.example.ui.components.DailyRatesAndPricesDialog
import com.example.ui.components.ExchangeRateBanner
import com.example.ui.components.MamoCategoryVisuals
import com.example.ui.theme.HeroOrangeCta
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.VibrantEmerald
import com.example.ui.viewmodel.HomeSummaryUiState

@Composable
fun DashboardScreen(
    uiState: HomeSummaryUiState,
    session: ActiveSession,
    prefs: AppPreferences,
    onUpdateRate: (Double, String?) -> Unit,
    onUpdateRateForDate: (String, Double, String?) -> Unit = { _, _, _ -> },
    onLoadDailyPriceSnapshots: () -> Unit = {},
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit = {},
    onNavigateToInvoices: () -> Unit = {},
    onToggleDisplayCurrency: () -> Unit = {},
    onOpenCategoryInInventory: (String?) -> Unit = { onNavigateToInventory() },
    onOpenProductSearchInInventory: (String) -> Unit = { onNavigateToInventory() },
    onOpenCategoriesTab: () -> Unit = { onOpenCategoryInInventory(null) },
    onAddProductToCart: (ProductEntity) -> Unit = { onNavigateToPos() },
    monthlyInsights: MonthlyProductInsights? = null,
    onQuickExpense: (() -> Unit)? = null,
    onOpenDailyClosing: (() -> Unit)? = null
) {
    val ext = LocalMamoColors.current
    val canSeeReports = session.role == UserRole.ADMIN || session.permissions.canViewReports
    val canSeeProfits = session.role == UserRole.ADMIN || session.permissions.canViewProfits

    var showRateDialog by remember { mutableStateOf(false) }
    var showDailyRatesDialog by remember { mutableStateOf(false) }
    var quickSearchText by remember { mutableStateOf("") }

    LaunchedEffect(showDailyRatesDialog) {
        if (showDailyRatesDialog) {
            onLoadDailyPriceSnapshots()
        }
    }

    val heroSalesDisplay = remember(uiState.todaySalesUsd, uiState.todaySalesSyp, prefs.displayCurrency) {
        if (prefs.displayCurrency == CurrencyCode.USD) uiState.todaySalesUsd else uiState.todaySalesSyp
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ext.softSheetBg)
            .testTag("dashboard_lazy_column"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // 1) Deep Dark Petrol-Teal Upper Showcase Zone (Search + Hero Banner + 4 Category Tiles)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(ext.darkCanvasStart, ext.darkCanvasEnd)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // White Pill Search Bar (matching Screenshot #4)
                OutlinedTextField(
                    value = quickSearchText,
                    onValueChange = { quickSearchText = it },
                    placeholder = {
                        Text(
                            "ابحث عن منتج أو صنف...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF6B7F78)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "بحث",
                            tint = Color(0xFF12183A)
                        )
                    },
                    trailingIcon = {
                        if (quickSearchText.isNotBlank()) {
                            TextButton(onClick = {
                                onOpenProductSearchInInventory(quickSearchText.trim())
                            }) {
                                Text("بحث", fontWeight = FontWeight.Bold, color = HeroOrangeCta)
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
                        focusedTextColor = Color(0xFF12183A),
                        unfocusedTextColor = Color(0xFF12183A)
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { onOpenProductSearchInInventory(quickSearchText.trim()) }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_search_input")
                )

                // Hero Banner Card ("أدوات حقيقية لبناء أفضل" + DeWalt photo + Orange "تسوق الآن >" + Live Sales Summary Pill)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF04171D)),
                    border = BorderStroke(1.dp, ext.darkBorder.copy(alpha = 0.7f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 198.dp)
                        .testTag("dashboard_hero_sales_card")
                ) {
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 198.dp)) {
                        Box(modifier = Modifier.matchParentSize()) {
                            // Left/End half realistic DeWalt tools photo fading cleanly into dark canvas
                            Image(
                                painter = painterResource(id = R.drawable.hero_home_tools),
                                contentDescription = "أدوات خردوات المامو",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.62f)
                                    .align(Alignment.CenterEnd)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            0.0f to Color(0xFF04171D),
                                            0.42f to Color(0xEB051D24),
                                            0.72f to Color(0x55051D24),
                                            1.0f to Color.Transparent
                                        )
                                    )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            // Top compact live sales + currency chip
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xAA0C2275),
                                    border = BorderStroke(1.dp, VibrantEmerald.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "مبيعات اليوم: ${NumberFormatter.formatCurrency(heroSalesDisplay, prefs.displayCurrency, prefs.digitStyle)}",
                                        color = Color(0xFFEAF0FF),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xCC112980),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .clickable(onClick = onToggleDisplayCurrency)
                                        .testTag("dashboard_currency_toggle")
                                ) {
                                    Text(
                                        text = if (prefs.displayCurrency == CurrencyCode.USD) prefs.usdCurrencySymbol else prefs.localCurrencySymbol,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "أدوات حقيقية",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = "لبناء أفضل",
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Black,
                                    color = VibrantEmerald
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = onNavigateToPos,
                                    shape = RoundedCornerShape(999.dp),
                                    color = HeroOrangeCta,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.testTag("dashboard_banner_shop_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "تسوق الآن",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                // Carousel-style indicator dots matching Screenshot #4
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 18.dp, height = 6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(VibrantEmerald)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.75f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.45f))
                                    )
                                }
                            }
                        }
                    }
                }

                // Wide, Clear Shopping & Multi-Category Quick Sale CTA directly below the hero banner
                Button(
                    onClick = onNavigateToPos,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HeroOrangeCta,
                        contentColor = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 4.dp,
                        pressedElevation = 1.dp
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("dashboard_quick_sale_btn")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.22f),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.ShoppingCart,
                                        contentDescription = "تسوق الآن وبيع سريع",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "تسوق الآن • بيع سريع",
                                    fontSize = 15.5.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                                Text(
                                    text = "اختر أدوات من عدة تصنيفات وأدرجها للفاتورة باسم الزبون",
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.94f)
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // 4 Colored Visual Category Photo Tiles (matching Screenshot #4)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "الأقسام",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenCategoriesTab)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "عرض الكل",
                                color = VibrantEmerald,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = VibrantEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    val featuredCategories = if (uiState.categories.isNotEmpty()) {
                        uiState.categories.take(4)
                    } else {
                        listOf(
                            CategoryEntity(id = "default_elec", name = "أدوات كهربائية", createdBy = "SYS"),
                            CategoryEntity(id = "default_hand", name = "أدوات يدوية", createdBy = "SYS"),
                            CategoryEntity(id = "default_paint", name = "دهانات ومواد بناء", createdBy = "SYS"),
                            CategoryEntity(id = "default_fast", name = "مستلزمات التثبيت", createdBy = "SYS")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_quick_actions_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        featuredCategories.forEachIndexed { idx, cat ->
                            HomeColoredCategorySquareTile(
                                category = cat,
                                index = idx,
                                onClick = {
                                    if (cat.id.startsWith("default_")) {
                                        onOpenCategoriesTab()
                                    } else {
                                        onOpenCategoryInInventory(cat.id)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_cat_${cat.id}")
                            )
                        }
                    }
                }
            }
        }

        // 2) Soft Off-White Rounded Lower Sheet ("الأكثر مبيعاً" + Product Showcase Cards + Helmet Banner + Rate)
        item {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = ext.softSheetBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Best Selling / Recent Products Header
                    if (onQuickExpense != null && onOpenDailyClosing != null) {
                        DashboardQuickActionsRow(
                            onQuickExpense = onQuickExpense,
                            onDailyClosing = onOpenDailyClosing
                        )
                    }
                    if (monthlyInsights != null && (monthlyInsights.topSelling.isNotEmpty() || monthlyInsights.lowestProfit.isNotEmpty())) {
                        MonthlyProductInsightsCard(
                            insights = monthlyInsights,
                            prefs = prefs,
                            canSeeProfit = canSeeProfits
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = HeroOrangeCta,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "الأكثر مبيعاً",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF12183A)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onNavigateToInventory)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "عرض الكل",
                                color = Color(0xFF364943),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = Color(0xFF364943),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (uiState.recentProducts.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(uiState.recentProducts, key = { _, p -> p.id }) { idx, prod ->
                                DashboardBestSellerCard(
                                    product = prod,
                                    isBestSellerBadge = idx == 0 || prod.quantity > 0.0,
                                    rate = uiState.currentExchangeRate,
                                    prefs = prefs,
                                    onCardClick = { onOpenProductSearchInInventory(prod.name) },
                                    onAddToCartClick = { onAddProductToCart(prod) },
                                    onQuickOrderClick = {
                                        onAddProductToCart(prod)
                                        onNavigateToPos()
                                    }
                                )
                            }
                        }
                    } else {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "ابدأ بإضافة منتجات متجرك لتظهر هنا",
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF12183A)
                                )
                                Button(
                                    onClick = onNavigateToInventory,
                                    colors = ButtonDefaults.buttonColors(containerColor = HeroOrangeCta)
                                ) {
                                    Text("إضافة أول منتج", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Bottom Dark Safety Helmet Promotional Card ("كل ما تحتاجه في مكان واحد" matching Screenshot #4)
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF081B66)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .padding(horizontal = 16.dp)
                            .clickable(onClick = onOpenCategoriesTab)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Image(
                                painter = painterResource(id = R.drawable.hero_home_helmet),
                                contentDescription = "كل ما تحتاجه في مكان واحد",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.54f)
                                    .align(Alignment.CenterEnd)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            0.0f to Color(0xFF081B66),
                                            0.48f to Color(0xE8081B66),
                                            0.80f to Color(0x40081B66),
                                            1.0f to Color.Transparent
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(horizontal = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "كل ما تحتاجه",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp
                                )
                                Text(
                                    text = "في مكان واحد",
                                    color = Color(0xFFFF8642),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    }

                    // Quick Action Strip (Purchase / Invoices / Inventory / Stocktake)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeMiniPillAction(
                            label = "الفواتير",
                            container = Color.White,
                            accent = Color(0xFF0A35E8),
                            onClick = onNavigateToInvoices,
                            modifier = Modifier.weight(1f).testTag("dashboard_purchase_btn")
                        )
                        HomeMiniPillAction(
                            label = "المخزون",
                            container = Color.White,
                            accent = Color(0xFF16A34A),
                            onClick = onNavigateToInventory,
                            modifier = Modifier.weight(1f).testTag("dashboard_add_product_btn")
                        )
                        HomeMiniPillAction(
                            label = "الأقسام",
                            container = Color.White,
                            accent = HeroOrangeCta,
                            onClick = onOpenCategoriesTab,
                            modifier = Modifier.weight(1f).testTag("dashboard_stocktake_btn")
                        )
                    }

                    // Exchange Rate Banner
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ExchangeRateBanner(
                            currentRate = uiState.currentExchangeRate,
                            isTodayMissing = uiState.isTodayRateMissing,
                            digitStyle = prefs.digitStyle,
                            onEditRateClick = {
                                if (session.role == UserRole.ADMIN || session.permissions.canEditPrices) {
                                    showRateDialog = true
                                }
                            },
                            onOpenDailyRatesClick = { showDailyRatesDialog = true }
                        )
                    }

                    // Worker Quick POS card (if restricted worker)
                    if (!canSeeReports && !canSeeProfits) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "مرحباً ${session.user.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF12183A)
                                )
                                Button(
                                    onClick = onNavigateToPos,
                                    colors = ButtonDefaults.buttonColors(containerColor = HeroOrangeCta, contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("worker_quick_pos_btn")
                                ) {
                                    Icon(Icons.Filled.PointOfSale, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("فتح سلة المبيعات السريعة", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRateDialog) {
        ExchangeRateEditDialog(
            currentRate = uiState.currentExchangeRate,
            onConfirm = { newRate, note ->
                onUpdateRate(newRate, note)
                showRateDialog = false
            },
            onDismiss = { showRateDialog = false }
        )
    }

    if (showDailyRatesDialog) {
        DailyRatesAndPricesDialog(
            currentRate = uiState.currentExchangeRate,
            rateHistory = uiState.rateHistory,
            priceSnapshotsByDate = uiState.dailyPriceSnapshotsByDate,
            digits = prefs.digitStyle,
            canEditRates = session.role == UserRole.ADMIN || session.permissions.canEditPrices,
            onSaveRateForDate = { dk, rate, note -> onUpdateRateForDate(dk, rate, note) },
            onDismiss = { showDailyRatesDialog = false }
        )
    }
}

@Composable
private fun HomeColoredCategorySquareTile(
    category: CategoryEntity,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visual = remember(category.name, index) { MamoCategoryVisuals.resolve(category.name, index) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = visual.tileGradientStart,
        shadowElevation = 3.dp,
        modifier = modifier
            .height(114.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.56f)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A242B))
            ) {
                Image(
                    painter = painterResource(id = visual.imageRes),
                    contentDescription = category.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.44f)
                    .background(
                        Brush.verticalGradient(
                            listOf(visual.tileGradientStart, visual.tileGradientEnd)
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = category.name,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(13.dp)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardBestSellerCard(
    product: ProductEntity,
    isBestSellerBadge: Boolean,
    rate: Double,
    prefs: AppPreferences,
    onCardClick: () -> Unit,
    onAddToCartClick: () -> Unit,
    onQuickOrderClick: () -> Unit
) {
    val retailCurr = CurrencyCode.fromCode(product.retailCurrency)
    val dispPrice = CurrencyConverter.convert(product.retailPrice, retailCurr, prefs.displayCurrency, rate)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFE3EBE7)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .width(154.dp)
            .clickable(onClick = onCardClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(94.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
            ) {
                if (!product.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUri,
                        contentDescription = product.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Build,
                            contentDescription = product.name,
                            tint = Color(0xFF0A35E8).copy(alpha = 0.42f),
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                if (isBestSellerBadge) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (product.quantity > 0.0) Color(0xFF16A34A) else Color(0xFFDC2626),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = if (product.quantity > 0.0) "الأكثر مبيعاً" else "نفد",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = product.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF12183A),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = NumberFormatter.formatCurrency(dispPrice, prefs.displayCurrency, prefs.digitStyle),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Black,
                color = Color(0xFF16A34A),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HeroOrangeCta,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = product.quantity > 0.0, onClick = onQuickOrderClick)
                        .alpha(if (product.quantity > 0.0) 1f else 0.45f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.ShoppingCart,
                            contentDescription = "إضافة وشراء",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFDCFCE7),
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = product.quantity > 0.0, onClick = onAddToCartClick)
                        .alpha(if (product.quantity > 0.0) 1f else 0.45f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.AddShoppingCart,
                            contentDescription = "إضافة للسلة",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeMiniPillAction(
    label: String,
    container: Color,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(1.dp, Color(0xFFDDE7E2)),
        shadowElevation = 1.dp,
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp
            )
        }
    }
}

@Composable
fun ExchangeRateEditDialog(
    currentRate: Double,
    onConfirm: (Double, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var rateText by remember { mutableStateOf(currentRate.toInt().toString()) }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تحديث سعر الصرف اليومي") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("1 دولار = ؟ ليرة سورية") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_exchange_rate_input")
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("ملاحظة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = rateText.toDoubleOrNull()
                    if (v != null && v > 0) onConfirm(v, noteText)
                },
                modifier = Modifier.testTag("dialog_exchange_rate_save")
            ) { Text("حفظ السعر") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
