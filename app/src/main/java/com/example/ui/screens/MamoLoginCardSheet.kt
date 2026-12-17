package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import com.example.data.local.entity.UserEntity
import com.example.domain.model.UserRole
import com.example.ui.components.BiometricAuthHelper
import com.example.ui.theme.IbmPlexArabicFontFamily

/**
 * بطاقة تسجيل الدخول البيضاء الصاعدة بالهوية الزرقاء الملكية (#0A35E8) والبرتقالية (#FF6A1A)
 * أسفل شعار MAMO HARDWARE.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MamoLoginCardSheet(
    timelineMs: Float,
    cardSlideFraction: Float,
    maxCardHeight: Dp,
    hasAdmin: Boolean,
    users: List<UserEntity>,
    storePhone: String,
    isBusy: Boolean,
    errorMessage: String?,
    onPinLogin: (userId: String, pin: String) -> Unit,
    onBiometricUnlock: () -> Unit,
    onOpenFirstRunSetup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity

    var selectedUserId by remember(users) { mutableStateOf(users.firstOrNull()?.id ?: "") }
    val selectedUser = remember(users, selectedUserId) {
        users.firstOrNull { it.id == selectedUserId } ?: users.firstOrNull()
    }
    var password by rememberSaveable { mutableStateOf("") }
    var obscure by rememberSaveable { mutableStateOf(true) }
    var passError by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showAdminCreateInfoDialog by remember { mutableStateOf(false) }

    val showBiometric = hasAdmin &&
        selectedUser?.role == UserRole.ADMIN.name &&
        selectedUser.biometricEnabled &&
        activity != null &&
        BiometricAuthHelper.canUseBiometric(activity)

    fun submit() {
        if (!hasAdmin) {
            onOpenFirstRunSetup()
            return
        }
        passError = if (password.length < 4) "أدخل رمز PIN أو كلمة المرور (4 أرقام على الأقل)" else null
        if (passError != null) return
        selectedUser?.let { onPinLogin(it.id, password) }
    }

    val cardShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val isInteractive = timelineMs >= 9100f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val cardH = size.height.coerceAtLeast(1f)
                translationY = (1f - cardSlideFraction) * cardH
                alpha = if (timelineMs >= 9000f) 1f else 0f
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // حافة خلفية زرقاء ناعمة تبرز عمق البطاقة البيضاء أسفل الشعار
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(9.dp)
                    .background(
                        color = MamoGlassColors.BlueRoyal.copy(alpha = 0.14f),
                        shape = cardShape
                    )
            )

            Surface(
                shape = cardShape,
                color = MamoGlassColors.CardWhite,
                border = BorderStroke(1.dp, MamoGlassColors.CardBorder),
                shadowElevation = 20.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxCardHeight)
                        .imePadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // مؤشر علوي مزدوج بالأزرق والبرتقالي
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(4.dp)
                                    .background(MamoGlassColors.BlueRoyal, RoundedCornerShape(999.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .background(MamoGlassColors.OrangeVibrant, CircleShape)
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // 1) الترحيب وعنوان المتجر
                        CardFieldStagger(timelineMs = timelineMs, index = 0) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "مرحبًا بك",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 25.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MamoGlassColors.InkNavy,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = if (hasAdmin) "متجر خردوات المامو • سجّل الدخول إلى حسابك" else "متجر خردوات المامو • إعداد حساب المدير",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 13.sp,
                                    color = MamoGlassColors.SlateMute,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // 2) شرائح اختيار المستخدم
                        if (hasAdmin && users.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            CardFieldStagger(timelineMs = timelineMs, index = 1) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    users.forEach { user ->
                                        val isSel = user.id == selectedUser?.id
                                        val isAdmin = user.role == UserRole.ADMIN.name
                                        FilterChip(
                                            selected = isSel,
                                            enabled = isInteractive,
                                            onClick = {
                                                selectedUserId = user.id
                                                password = ""
                                                passError = null
                                            },
                                            label = {
                                                Text(
                                                    user.name,
                                                    fontFamily = IbmPlexArabicFontFamily,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (isAdmin) Icons.Filled.AdminPanelSettings else Icons.Filled.Person,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = MamoGlassColors.CardFieldBg,
                                                labelColor = MamoGlassColors.SlateMute,
                                                iconColor = MamoGlassColors.SlateMute,
                                                selectedContainerColor = MamoGlassColors.BlueTint,
                                                selectedLabelColor = MamoGlassColors.BlueRoyal,
                                                selectedLeadingIconColor = if (isAdmin) MamoGlassColors.OrangeVibrant else MamoGlassColors.BlueRoyal
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSel,
                                                borderColor = MamoGlassColors.CardBorder,
                                                selectedBorderColor = MamoGlassColors.BlueRoyal
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("user_select_${user.id}")
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // 3) حقل رمز الدخول / كلمة المرور
                        CardFieldStagger(timelineMs = timelineMs, index = 2) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = {
                                    password = it
                                    passError = null
                                },
                                enabled = isInteractive && !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("glass_login_pin_input"),
                                placeholder = {
                                    Text(
                                        text = if (hasAdmin) "كلمة المرور / رمز PIN" else "اضغط تسجيل الدخول لإعداد حساب المدير",
                                        fontFamily = IbmPlexArabicFontFamily,
                                        color = MamoGlassColors.SlateMute
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = MamoGlassColors.BlueRoyal
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { obscure = !obscure },
                                        enabled = isInteractive
                                    ) {
                                        Icon(
                                            if (obscure) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "إظهار أو إخفاء الرمز",
                                            tint = MamoGlassColors.BlueRoyal,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                                singleLine = true,
                                isError = passError != null,
                                supportingText = passError?.let { { Text(it, fontFamily = IbmPlexArabicFontFamily) } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                shape = RoundedCornerShape(14.dp),
                                colors = blueOrangeLoginFieldColors()
                            )
                        }

                        // 4) نسيت كلمة السر + البصمة
                        CardFieldStagger(timelineMs = timelineMs, index = 3) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(enabled = isInteractive) { showForgotDialog = true }
                                        .padding(horizontal = 4.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = "هل نسيت كلمة السر؟",
                                        fontFamily = IbmPlexArabicFontFamily,
                                        color = MamoGlassColors.BlueRoyal,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                                if (showBiometric) {
                                    TextButton(
                                        onClick = {
                                            BiometricAuthHelper.authenticate(
                                                activity = activity,
                                                onSuccess = onBiometricUnlock,
                                                onError = {}
                                            )
                                        },
                                        enabled = isInteractive && !isBusy,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("biometric_login_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.Fingerprint,
                                            contentDescription = "فتح بالبصمة",
                                            tint = MamoGlassColors.OrangeVibrant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "فتح بالبصمة",
                                            fontFamily = IbmPlexArabicFontFamily,
                                            color = MamoGlassColors.BlueRoyal,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                fontFamily = IbmPlexArabicFontFamily,
                                color = Color(0xFFDC2626),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 4.dp)
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // 5) زر تسجيل الدخول الأساسي بالتدرج الأزرق الملكي
                        CardFieldStagger(timelineMs = timelineMs, index = 4) {
                            Button(
                                onClick = { submit() },
                                enabled = isInteractive && !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("pin_submit_button"),
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color.White,
                                    disabledContainerColor = MamoGlassColors.BlueRoyal.copy(alpha = 0.45f),
                                    disabledContentColor = Color.White
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(MamoGlassColors.BlueHi, MamoGlassColors.BlueRoyal, MamoGlassColors.BlueLo)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.8.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Text(
                                            text = if (hasAdmin) "تسجيل الدخول" else "إعداد حساب المدير الآن",
                                            fontFamily = IbmPlexArabicFontFamily,
                                            fontSize = 16.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // 6) فاصل "أو"
                        CardFieldStagger(timelineMs = timelineMs, index = 5) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MamoGlassColors.CardBorder
                                )
                                Text(
                                    text = "أو",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 13.sp,
                                    color = MamoGlassColors.SlateMute
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = MamoGlassColors.CardBorder
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // 7) زر إنشاء حساب بإطار برتقالي صناعي أنيق
                        CardFieldStagger(timelineMs = timelineMs, index = 6) {
                            OutlinedButton(
                                onClick = {
                                    if (!hasAdmin) {
                                        onOpenFirstRunSetup()
                                    } else {
                                        showAdminCreateInfoDialog = true
                                    }
                                },
                                enabled = isInteractive && !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("glass_login_secondary_btn"),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.5.dp, MamoGlassColors.OrangeVibrant),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MamoGlassColors.OrangeTint.copy(alpha = 0.45f),
                                    contentColor = MamoGlassColors.OrangeVibrant
                                )
                            ) {
                                Text(
                                    text = "إنشاء حساب",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                    }

                    // زر الدعم العائم البرتقالي أسفل يسار البطاقة (Alignment.BottomEnd في RTL)
                    CardFieldStagger(
                        timelineMs = timelineMs,
                        index = 6,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MamoGlassColors.OrangeVibrant,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clickable(enabled = isInteractive) { showSupportDialog = true }
                                .testTag("glass_login_support_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.SupportAgent,
                                    contentDescription = "الدعم والمساعدة",
                                    tint = Color.White,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("استعادة الدخول", fontFamily = IbmPlexArabicFontFamily) },
            text = {
                Text(
                    text = if (showBiometric) {
                        "يعمل التطبيق محلياً بالكامل على SQLite. يمكنك فتح حساب المدير فوراً باستخدام بصمة الإصبع ثم تحديث رمز PIN من الإعدادات."
                    } else {
                        "يعمل التطبيق محلياً بالكامل على SQLite دون خادم كلمات مرور خارجي. إذا نسيت رمز عامل، يمكن للمدير إعادة تعيينه من شاشة العمال والصلاحيات."
                    },
                    fontFamily = IbmPlexArabicFontFamily
                )
            },
            confirmButton = {
                if (showBiometric) {
                    Button(
                        onClick = {
                            showForgotDialog = false
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                onSuccess = onBiometricUnlock,
                                onError = {}
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MamoGlassColors.BlueRoyal)
                    ) { Text("فتح بالبصمة", fontFamily = IbmPlexArabicFontFamily) }
                } else {
                    TextButton(onClick = { showForgotDialog = false }) {
                        Text("حسناً", fontFamily = IbmPlexArabicFontFamily)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) {
                    Text("إغلاق", fontFamily = IbmPlexArabicFontFamily)
                }
            }
        )
    }

    if (showAdminCreateInfoDialog) {
        AlertDialog(
            onDismissRequest = { showAdminCreateInfoDialog = false },
            title = { Text("إضافة حساب عامل جديد", fontFamily = IbmPlexArabicFontFamily) },
            text = {
                Text(
                    "حساب المدير الرئيسي مُعدّ بالفعل على هذا الجهاز. لإضافة حساب بائع أو محاسب جديد، سجّل دخول المدير أولاً ثم انتقل إلى (المزيد ← العمال والصلاحيات).",
                    fontFamily = IbmPlexArabicFontFamily
                )
            },
            confirmButton = {
                TextButton(onClick = { showAdminCreateInfoDialog = false }) {
                    Text("فهمت", fontFamily = IbmPlexArabicFontFamily)
                }
            }
        )
    }

    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("دعم متجر خردوات المامو", fontFamily = IbmPlexArabicFontFamily) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("• قاعدة البيانات محلية 100% (SQLite Offline-First).", fontFamily = IbmPlexArabicFontFamily)
                    Text("• النسخ السحابي الاختياري عبر Google Drive متاح من إعدادات النسخ الاحتياطي.", fontFamily = IbmPlexArabicFontFamily)
                    if (storePhone.isNotBlank()) {
                        Text("• هاتف المتجر المسجل: $storePhone", fontFamily = IbmPlexArabicFontFamily)
                    }
                }
            },
            confirmButton = {
                if (storePhone.isNotBlank()) {
                    Button(
                        onClick = {
                            showSupportDialog = false
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, "tel:$storePhone".toUri()))
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MamoGlassColors.BlueRoyal)
                    ) {
                        Icon(Icons.Filled.Phone, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("اتصال", fontFamily = IbmPlexArabicFontFamily)
                    }
                } else {
                    TextButton(onClick = { showSupportDialog = false }) {
                        Text("إغلاق", fontFamily = IbmPlexArabicFontFamily)
                    }
                }
            },
            dismissButton = {
                if (storePhone.isNotBlank()) {
                    TextButton(onClick = { showSupportDialog = false }) {
                        Text("إغلاق", fontFamily = IbmPlexArabicFontFamily)
                    }
                }
            }
        )
    }
}

@Composable
private fun CardFieldStagger(
    timelineMs: Float,
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val startMs = 9220f + index * 55f
    val p = MamoTimelineMath.msSeg(timelineMs, startMs, startMs + 200f, MamoTimelineMath.OutEase)
    Box(
        modifier = modifier.graphicsLayer {
            alpha = p
            translationY = (1f - p) * 14.dp.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun blueOrangeLoginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MamoGlassColors.BlueRoyal,
    unfocusedBorderColor = MamoGlassColors.CardBorder,
    focusedContainerColor = MamoGlassColors.CardFieldBg,
    unfocusedContainerColor = MamoGlassColors.CardFieldBg,
    errorBorderColor = Color(0xFFDC2626),
    focusedTextColor = MamoGlassColors.InkNavy,
    unfocusedTextColor = MamoGlassColors.InkNavy,
    cursorColor = MamoGlassColors.BlueRoyal
)
