package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.PurchaseInvoiceEntity
import com.example.data.local.entity.ReturnEntity
import com.example.data.local.entity.SalesInvoiceEntity
import com.example.data.preferences.AppPreferences
import com.example.domain.engine.InvoiceCashStatus
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.CurrencyCode
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors

enum class InvoiceColorKind(val labelAr: String) {
    SALE("بيع"),
    PURCHASE("شراء"),
    INSTALLMENT("تقسيط"),
    DEBT("دين"),
    CANCELLED("ملغاة")
}

enum class InvoiceTypeFilter(val kind: InvoiceColorKind, val tag: String) {
    SALE(InvoiceColorKind.SALE, "invoice_type_chip_sale"),
    PURCHASE(InvoiceColorKind.PURCHASE, "invoice_type_chip_purchase"),
    INSTALLMENT(InvoiceColorKind.INSTALLMENT, "invoice_type_chip_installment"),
    DEBT(InvoiceColorKind.DEBT, "invoice_type_chip_debt")
}

data class InvoiceVisualStyle(
    val kind: InvoiceColorKind,
    val accent: Color,
    val cardBackground: Color,
    val borderColor: Color,
    val badgeBackground: Color,
    val badgeContent: Color,
    val icon: ImageVector
)

@Composable
fun rememberInvoiceVisualStyle(kind: InvoiceColorKind): InvoiceVisualStyle {
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.45f
    return when (kind) {
        InvoiceColorKind.SALE -> if (isDarkSurface) {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF4ADE80),
                cardBackground = Color(0xFF0D281A),
                borderColor = Color(0xFF22C55E).copy(alpha = 0.45f),
                badgeBackground = Color(0xFF14532D),
                badgeContent = Color(0xFFBBF7D0),
                icon = Icons.Filled.PointOfSale
            )
        } else {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF15803D),
                cardBackground = Color(0xFFF0FDF4),
                borderColor = Color(0xFF16A34A).copy(alpha = 0.35f),
                badgeBackground = Color(0xFFDCFCE7),
                badgeContent = Color(0xFF166534),
                icon = Icons.Filled.PointOfSale
            )
        }
        InvoiceColorKind.PURCHASE -> if (isDarkSurface) {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF60A5FA),
                cardBackground = Color(0xFF0F1F3D),
                borderColor = Color(0xFF3B82F6).copy(alpha = 0.48f),
                badgeBackground = Color(0xFF1E3A8A),
                badgeContent = Color(0xFFDBEAFE),
                icon = Icons.Filled.ShoppingBag
            )
        } else {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF1D4ED8),
                cardBackground = Color(0xFFEFF6FF),
                borderColor = Color(0xFF2563EB).copy(alpha = 0.35f),
                badgeBackground = Color(0xFFDBEAFE),
                badgeContent = Color(0xFF1E40AF),
                icon = Icons.Filled.ShoppingBag
            )
        }
        InvoiceColorKind.INSTALLMENT -> if (isDarkSurface) {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFFA78BFA),
                cardBackground = Color(0xFF1E1338),
                borderColor = Color(0xFF8B5CF6).copy(alpha = 0.50f),
                badgeBackground = Color(0xFF4C1D95),
                badgeContent = Color(0xFFEDE9FE),
                icon = Icons.Filled.Schedule
            )
        } else {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF6D28D9),
                cardBackground = Color(0xFFF5F3FF),
                borderColor = Color(0xFF7C3AED).copy(alpha = 0.38f),
                badgeBackground = Color(0xFFEDE9FE),
                badgeContent = Color(0xFF5B21B6),
                icon = Icons.Filled.Schedule
            )
        }
        InvoiceColorKind.DEBT -> if (isDarkSurface) {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFFFB7185),
                cardBackground = Color(0xFF311018),
                borderColor = Color(0xFFF43F5E).copy(alpha = 0.48f),
                badgeBackground = Color(0xFF881337),
                badgeContent = Color(0xFFFFE4E6),
                icon = Icons.Filled.AccountBalanceWallet
            )
        } else {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFFDC2626),
                cardBackground = Color(0xFFFEF2F2),
                borderColor = Color(0xFFEF4444).copy(alpha = 0.38f),
                badgeBackground = Color(0xFFFEE2E2),
                badgeContent = Color(0xFF991B1B),
                icon = Icons.Filled.AccountBalanceWallet
            )
        }
        InvoiceColorKind.CANCELLED -> if (isDarkSurface) {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF94A3B8),
                cardBackground = Color(0xFF1E293B),
                borderColor = Color(0xFF475569).copy(alpha = 0.5f),
                badgeBackground = Color(0xFF334155),
                badgeContent = Color(0xFFCBD5E1),
                icon = Icons.Filled.Cancel
            )
        } else {
            InvoiceVisualStyle(
                kind = kind,
                accent = Color(0xFF64748B),
                cardBackground = Color(0xFFF8FAFC),
                borderColor = Color(0xFFCBD5E1),
                badgeBackground = Color(0xFFE2E8F0),
                badgeContent = Color(0xFF475569),
                icon = Icons.Filled.Cancel
            )
        }
    }
}

fun resolveSaleColorKind(
    inv: SalesInvoiceEntity,
    ledgerStatus: InvoiceCashStatus?
): InvoiceColorKind {
    if (inv.isCancelled) return InvoiceColorKind.CANCELLED
    val effectiveStatus = ledgerStatus?.effectivePaymentStatus ?: inv.paymentStatus
    val collected = ledgerStatus?.totalCollectedUsd ?: inv.paidUsd
    val netTotal = ledgerStatus?.netInvoiceTotalUsd ?: inv.totalUsd
    return when {
        effectiveStatus == "PAID" -> InvoiceColorKind.SALE
        effectiveStatus == "PARTIAL" -> InvoiceColorKind.INSTALLMENT
        collected > 0.005 && collected < netTotal - 0.005 -> InvoiceColorKind.INSTALLMENT
        inv.paymentMethod.equals("PARTIAL", ignoreCase = true) ||
            inv.paymentMethod.equals("INSTALLMENT", ignoreCase = true) -> InvoiceColorKind.INSTALLMENT
        else -> InvoiceColorKind.DEBT
    }
}

fun resolvePurchaseSettlementKind(inv: PurchaseInvoiceEntity): InvoiceColorKind? {
    val isPartial = inv.paymentStatus == "PARTIAL" ||
        (inv.paidUsd > 0.005 && inv.remainingUsd > 0.005) ||
        inv.paymentMethod.equals("PARTIAL", ignoreCase = true) ||
        inv.paymentMethod.equals("INSTALLMENT", ignoreCase = true)
    return when {
        inv.paymentStatus == "PAID" && inv.remainingUsd <= 0.005 -> null
        isPartial -> InvoiceColorKind.INSTALLMENT
        else -> InvoiceColorKind.DEBT
    }
}

@Composable
fun InvoiceColorCategoryTile(
    filter: InvoiceTypeFilter,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = rememberInvoiceVisualStyle(filter.kind)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) style.accent else style.cardBackground,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) style.accent else style.borderColor),
        tonalElevation = if (selected) 3.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 50.dp)
            .testTag(filter.tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                color = if (selected) Color.White else style.accent,
                maxLines = 1,
                modifier = Modifier.testTag("${filter.tag}_count")
            )
            Spacer(Modifier.height(1.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = style.icon,
                    contentDescription = filter.kind.labelAr,
                    tint = if (selected) Color.White else style.accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = filter.kind.labelAr,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) Color.White.copy(alpha = 0.96f) else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ColorCodedSaleInvoiceCard(
    inv: SalesInvoiceEntity,
    ledgerStatus: InvoiceCashStatus?,
    prefs: AppPreferences,
    canSeeProfit: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRepeat: (() -> Unit)? = null
) {
    val kind = resolveSaleColorKind(inv, ledgerStatus)
    val style = rememberInvoiceVisualStyle(kind)
    val ext = LocalMamoColors.current
    val netTotal = ledgerStatus?.netInvoiceTotalUsd ?: inv.totalUsd
    val collected = (ledgerStatus?.totalCollectedUsd ?: inv.paidUsd).coerceAtLeast(0.0)
    val remaining = (netTotal - collected).coerceAtLeast(0.0)
    val returnedDelta = (inv.totalUsd - netTotal).coerceAtLeast(0.0)

    val pillLabel = when (kind) {
        InvoiceColorKind.CANCELLED -> "ملغاة"
        InvoiceColorKind.SALE -> "بيع • مدفوعة"
        InvoiceColorKind.INSTALLMENT -> "تقسيط"
        InvoiceColorKind.DEBT -> "دين"
        InvoiceColorKind.PURCHASE -> "شراء"
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("sale_invoice_${inv.invoiceNumber}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = style.cardBackground),
        border = BorderStroke(1.dp, style.borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(style.accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(style.badgeBackground),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = style.icon,
                                contentDescription = pillLabel,
                                tint = style.badgeContent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "فاتورة بيع #${inv.invoiceNumber}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = inv.customerName.ifBlank { "زبون نقدي" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusPill(pillLabel, style.badgeBackground, style.badgeContent)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${inv.userName} • ${NumberFormatter.formatDateTime(inv.createdAt, prefs.digitStyle)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = NumberFormatter.formatDualCurrency(netTotal, inv.exchangeRateAtCreation, prefs.digitStyle),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = style.accent
                        )
                        if (returnedDelta > 0.005) {
                            Text(
                                text = "خصم مرتجع: -${NumberFormatter.formatCurrency(returnedDelta, CurrencyCode.USD, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.warning
                            )
                        }
                    }
                }

                if (kind == InvoiceColorKind.INSTALLMENT && netTotal > 0.005) {
                    val ratio = (collected / netTotal).toFloat().coerceIn(0f, 1f)
                    val pct = (ratio * 100).toInt()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = style.accent,
                            trackColor = style.badgeBackground,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "مدفوع: ${NumberFormatter.formatCurrency(collected, CurrencyCode.USD, prefs.digitStyle)} ($pct%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = style.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "متبقي: ${NumberFormatter.formatCurrency(remaining, CurrencyCode.USD, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else if (kind == InvoiceColorKind.DEBT && remaining > 0.005) {
                    Surface(
                        color = style.badgeBackground.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "مبلغ الدين المتبقي: ${NumberFormatter.formatDualCurrency(remaining, inv.exchangeRateAtCreation, prefs.digitStyle)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = style.badgeContent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (canSeeProfit && !inv.isCancelled) {
                    val realized = ledgerStatus?.realizedProfitUsd ?: inv.totalProfitUsd
                    val expected = ledgerStatus?.expectedProfitUsd ?: 0.0
                    val realizedSyp = realized * inv.exchangeRateAtCreation
                    Text(
                        text = "ربح محقق: ${NumberFormatter.formatDualCurrencyExact(realized, realizedSyp, prefs.digitStyle)}" +
                            if (expected > 0.01) " • متوقع من الدين: ${NumberFormatter.formatCurrency(expected, CurrencyCode.USD, prefs.digitStyle)}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.profit,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (onRepeat != null && !inv.isCancelled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRepeat,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("invoice_repeat_btn_${inv.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Replay,
                                contentDescription = "تكرار وتعديل الفاتورة",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "تكرار / تعديل",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ColorCodedPurchaseInvoiceCard(
    inv: PurchaseInvoiceEntity,
    prefs: AppPreferences,
    onSharePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val purchaseStyle = rememberInvoiceVisualStyle(InvoiceColorKind.PURCHASE)
    val settlementKind = resolvePurchaseSettlementKind(inv)
    val settlementStyle = settlementKind?.let { rememberInvoiceVisualStyle(it) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("purchase_invoice_${inv.invoiceNumber}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = purchaseStyle.cardBackground),
        border = BorderStroke(1.dp, purchaseStyle.borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(purchaseStyle.accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(purchaseStyle.badgeBackground),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = purchaseStyle.icon,
                                contentDescription = "فاتورة شراء",
                                tint = purchaseStyle.badgeContent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "فاتورة شراء #${inv.invoiceNumber}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = inv.supplierName.ifBlank { "مورد عام" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusPill("شراء", purchaseStyle.badgeBackground, purchaseStyle.badgeContent)
                        if (settlementStyle != null) {
                            StatusPill(
                                label = settlementStyle.kind.labelAr,
                                containerColor = settlementStyle.badgeBackground,
                                contentColor = settlementStyle.badgeContent
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${NumberFormatter.formatDateTime(inv.createdAt, prefs.digitStyle)} • صرف: ${NumberFormatter.formatNumber(inv.exchangeRateAtCreation, 0, prefs.digitStyle)} ل.س",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = NumberFormatter.formatDualCurrency(inv.totalUsd, inv.exchangeRateAtCreation, prefs.digitStyle),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = purchaseStyle.accent
                    )
                }

                if (settlementKind == InvoiceColorKind.INSTALLMENT && inv.totalUsd > 0.005) {
                    val ratio = (inv.paidUsd / inv.totalUsd).toFloat().coerceIn(0f, 1f)
                    val pct = (ratio * 100).toInt()
                    val purpleAccent = settlementStyle?.accent ?: purchaseStyle.accent
                    val purpleTrack = settlementStyle?.badgeBackground ?: purchaseStyle.badgeBackground
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = purpleAccent,
                            trackColor = purpleTrack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                        Text(
                            text = "تقسيط شراء • مدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD, prefs.digitStyle)} ($pct%) • متبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, prefs.digitStyle)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = purpleAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        text = "المدفوع: ${NumberFormatter.formatCurrency(inv.paidUsd, CurrencyCode.USD, prefs.digitStyle)} • المتبقي: ${NumberFormatter.formatCurrency(inv.remainingUsd, CurrencyCode.USD, prefs.digitStyle)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settlementKind == InvoiceColorKind.DEBT) {
                            settlementStyle?.accent ?: MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (settlementKind == InvoiceColorKind.DEBT) FontWeight.Bold else FontWeight.Normal
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onSharePdf,
                        border = BorderStroke(1.dp, purchaseStyle.accent.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = purchaseStyle.accent)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مشاركة PDF")
                    }
                }
            }
        }
    }
}

@Composable
fun ColorCodedReturnCard(
    ret: ReturnEntity,
    prefs: AppPreferences,
    modifier: Modifier = Modifier,
    onPrintThermal: (() -> Unit)? = null,
    onSharePdf: (() -> Unit)? = null
) {
    val ext = LocalMamoColors.current
    val isSaleReturn = ret.returnType == "SALE_RETURN"
    val kindStyle = rememberInvoiceVisualStyle(
        if (isSaleReturn) InvoiceColorKind.SALE else InvoiceColorKind.PURCHASE
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(ext.warning)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(ext.warningContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.AssignmentReturn,
                                contentDescription = null,
                                tint = ext.warning,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "${if (isSaleReturn) "مرتجع مبيع" else "مرتجع شراء"} #${ret.returnNumber}",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    StatusPill(
                        label = if (isSaleReturn) "بيع" else "شراء",
                        containerColor = kindStyle.badgeBackground,
                        contentColor = kindStyle.badgeContent
                    )
                }
                Text("${ret.productName} • الكمية: ${NumberFormatter.formatNumber(ret.quantity, 1, prefs.digitStyle)} • الطرف: ${ret.partyName}")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = NumberFormatter.formatDateTime(ret.createdAt, prefs.digitStyle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "المبلغ: ${NumberFormatter.formatDualCurrency(ret.totalAmountUsd, ret.exchangeRateAtCreation, prefs.digitStyle)}",
                        color = ext.warning,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (onPrintThermal != null || onSharePdf != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onPrintThermal != null) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = onPrintThermal,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("return_receipt_print_btn_${ret.id}")
                            ) {
                                Text("طباعة حرارية", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onSharePdf != null) {
                            androidx.compose.material3.OutlinedButton(
                                onClick = onSharePdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("return_receipt_pdf_btn_${ret.id}")
                            ) {
                                Text("مشاركة PDF", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InvoicesSelectiveExportDialog(
    onExportInvoicesOnlySaf: () -> Unit,
    onShareInvoicesOnlyJson: () -> Unit,
    onExportCatalogOnlySaf: () -> Unit,
    onShareCatalogOnlyJson: () -> Unit,
    onDismiss: () -> Unit
) {
    val saleStyle = rememberInvoiceVisualStyle(InvoiceColorKind.SALE)
    val purchaseStyle = rememberInvoiceVisualStyle(InvoiceColorKind.PURCHASE)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("invoices_export_dialog"),
        title = { Text("تصدير انتقائي (فواتير أو تصنيفات)", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = saleStyle.cardBackground,
                    border = BorderStroke(1.dp, saleStyle.borderColor)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Payments, contentDescription = null, tint = saleStyle.accent, modifier = Modifier.size(18.dp))
                            Text("تصدير الفواتير فقط بشكل شامل", fontWeight = FontWeight.Bold, color = saleStyle.accent)
                        }
                        Text(
                            "يشمل فواتير البيع والشراء والمرتجعات والبنود والدفعات والديون المرتبطة وأسماء الزبائن والموردين فقط.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onExportInvoicesOnlySaf()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = saleStyle.accent),
                                modifier = Modifier.weight(1f).testTag("invoices_dialog_export_invoices_saf_btn")
                            ) {
                                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ JSON")
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onShareInvoicesOnlyJson()
                                },
                                modifier = Modifier.weight(1f).testTag("invoices_dialog_share_invoices_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                        }
                    }
                }

                HorizontalDivider()

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = purchaseStyle.cardBackground,
                    border = BorderStroke(1.dp, purchaseStyle.borderColor)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Inventory2, contentDescription = null, tint = purchaseStyle.accent, modifier = Modifier.size(18.dp))
                            Text("تصدير التصنيفات والأصناف فقط", fontWeight = FontWeight.Bold, color = purchaseStyle.accent)
                        }
                        Text(
                            "يُصدّر التصنيفات والأصناف والأسعار والباركود فقط دون أي فواتير أو حسابات.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onExportCatalogOnlySaf()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = purchaseStyle.accent),
                                modifier = Modifier.weight(1f).testTag("invoices_dialog_export_catalog_saf_btn")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("حفظ JSON")
                            }
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onShareCatalogOnlyJson()
                                },
                                modifier = Modifier.weight(1f).testTag("invoices_dialog_share_catalog_btn")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("مشاركة")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
