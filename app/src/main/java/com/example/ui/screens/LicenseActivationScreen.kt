package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.MamoBrandLogo
import com.example.ui.components.secretTripleTapRightSwipe
import com.example.ui.theme.IbmPlexArabicFontFamily
import com.example.ui.theme.InterFontFamily
import kotlinx.coroutines.delay

@Composable
fun LicenseActivationScreen(
    deviceDisplayCode: String,
    isBusy: Boolean,
    errorMessage: String?,
    cooldownSeconds: Long,
    onActivateKey: (String) -> Unit,
    onClearError: () -> Unit,
    onExitApp: () -> Unit = {},
    hasRecoverableExpiredLicense: Boolean = false,
    onCheckRenewal: () -> Unit = {},
    onSecretOwnerGesture: () -> Unit = {}
) {
    // Back button never bypasses the mandatory license gate; exits/minimizes app instead.
    BackHandler(enabled = true) {
        onExitApp()
    }

    var licenseKeyInput by remember { mutableStateOf("") }
    var copiedDeviceCode by remember { mutableStateOf(false) }
    var remainingCooldown by remember(cooldownSeconds) { mutableLongStateOf(cooldownSeconds) }
    val clipboardManager = LocalClipboardManager.current

    LaunchedEffect(cooldownSeconds) {
        remainingCooldown = cooldownSeconds
        while (remainingCooldown > 0L) {
            delay(1000L)
            remainingCooldown = (remainingCooldown - 1L).coerceAtLeast(0L)
        }
    }

    LaunchedEffect(copiedDeviceCode) {
        if (copiedDeviceCode) {
            delay(1800L)
            copiedDeviceCode = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MamoGlassColors.PaperWhite)
            .testTag("license_activation_screen")
    ) {
        // Architectural blueprint dot grid matching splash & login identity
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stepPx = 22.dp.toPx()
            val radiusPx = 1.2.dp.toPx()
            val dotColor = MamoGlassColors.BlueRoyal.copy(alpha = 0.08f)
            var y = stepPx * 0.5f
            while (y < size.height) {
                var x = stepPx * 0.5f
                while (x < size.width) {
                    drawCircle(
                        color = dotColor,
                        radius = radiusPx,
                        center = Offset(x, y)
                    )
                    x += stepPx
                }
                y += stepPx
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MamoGlassColors.BlueRoyal,
                    shadowElevation = 10.dp,
                    border = BorderStroke(2.dp, MamoGlassColors.OrangeVibrant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .secretTripleTapRightSwipe(
                            enabled = true,
                            minSwipeDistance = 24.dp,
                            onTriggered = onSecretOwnerGesture
                        )
                        .testTag("license_logo_secret_trigger")
                ) {
                    Box(modifier = Modifier.padding(6.dp)) {
                        MamoBrandLogo(size = 76.dp)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MamoGlassColors.OrangeTint,
                    border = BorderStroke(1.dp, MamoGlassColors.OrangeVibrant.copy(alpha = 0.35f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MamoGlassColors.OrangeVibrant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "ترخيص استخدام واحد • مرتبط ببصمة الجهاز",
                            fontFamily = IbmPlexArabicFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MamoGlassColors.InkNavy
                        )
                    }
                }

                Text(
                    text = "تفعيل متجر خردوات المامو",
                    fontFamily = IbmPlexArabicFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 23.sp,
                    color = MamoGlassColors.InkNavy,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "أدخل مفتاح الترخيص الخاص بك لمرة واحدة لربط التطبيق بهذا الجهاز. لن يعمل التطبيق قبل إتمام التفعيل.",
                    fontFamily = IbmPlexArabicFontFamily,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp,
                    color = MamoGlassColors.SlateMute,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MamoGlassColors.CardWhite,
                    border = BorderStroke(1.dp, MamoGlassColors.CardBorder),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Device fingerprint reference pill
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MamoGlassColors.BlueTint,
                            border = BorderStroke(1.dp, MamoGlassColors.CardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Fingerprint,
                                        contentDescription = "بصمة الجهاز",
                                        tint = MamoGlassColors.BlueRoyal,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = "بصمة الجهاز المرجعية",
                                            fontFamily = IbmPlexArabicFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MamoGlassColors.SlateMute
                                        )
                                        Text(
                                            text = deviceDisplayCode,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            letterSpacing = 1.sp,
                                            color = MamoGlassColors.InkNavy,
                                            modifier = Modifier.testTag("device_fingerprint_code")
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(deviceDisplayCode))
                                        copiedDeviceCode = true
                                    },
                                    modifier = Modifier.testTag("copy_device_fingerprint_button")
                                ) {
                                    Icon(
                                        imageVector = if (copiedDeviceCode) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                        contentDescription = "نسخ بصمة الجهاز",
                                        tint = if (copiedDeviceCode) MamoGlassColors.OrangeVibrant else MamoGlassColors.BlueRoyal,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = licenseKeyInput,
                            onValueChange = { updated ->
                                licenseKeyInput = updated.replace("\n", "")
                                if (errorMessage != null) onClearError()
                            },
                            label = {
                                Text(
                                    text = "مفتاح الترخيص",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            placeholder = {
                                Text(
                                    text = "MAMO-XXXX-XXXX-XXXX",
                                    fontFamily = InterFontFamily,
                                    color = MamoGlassColors.SlateMute.copy(alpha = 0.7f)
                                )
                            },
                            textStyle = TextStyle(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                letterSpacing = 1.1.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = null,
                                    tint = MamoGlassColors.BlueRoyal
                                )
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (licenseKeyInput.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                licenseKeyInput = ""
                                                onClearError()
                                            },
                                            modifier = Modifier.testTag("clear_license_key_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "مسح المفتاح",
                                                tint = MamoGlassColors.SlateMute,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        TextButton(
                                            onClick = {
                                                val pasted = clipboardManager.getText()?.text.orEmpty().trim()
                                                if (pasted.isNotEmpty()) {
                                                    licenseKeyInput = pasted
                                                    onClearError()
                                                }
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("paste_license_key_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.ContentPaste,
                                                contentDescription = "لصق المفتاح",
                                                tint = MamoGlassColors.OrangeVibrant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "لصق",
                                                fontFamily = IbmPlexArabicFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = MamoGlassColors.OrangeVibrant
                                            )
                                        }
                                    }
                                }
                            },
                            singleLine = true,
                            enabled = !isBusy,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (!isBusy && remainingCooldown == 0L && licenseKeyInput.isNotBlank()) {
                                        onActivateKey(licenseKeyInput)
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MamoGlassColors.CardFieldBg,
                                unfocusedContainerColor = MamoGlassColors.CardFieldBg,
                                focusedBorderColor = MamoGlassColors.BlueRoyal,
                                unfocusedBorderColor = MamoGlassColors.CardBorder,
                                focusedTextColor = MamoGlassColors.InkNavy,
                                unfocusedTextColor = MamoGlassColors.InkNavy,
                                focusedLabelColor = MamoGlassColors.BlueRoyal,
                                unfocusedLabelColor = MamoGlassColors.SlateMute
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("license_key_input")
                        )

                        AnimatedVisibility(
                            visible = !errorMessage.isNullOrBlank() || remainingCooldown > 0L,
                            enter = fadeIn()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                val displayMsg = when {
                                    remainingCooldown > 0L && !errorMessage.isNullOrBlank() ->
                                        errorMessage
                                    remainingCooldown > 0L ->
                                        "تم تفعيل الحماية المؤقتة: انتظر $remainingCooldown ثانية قبل المحاولة التالية."
                                    else -> errorMessage.orEmpty()
                                }
                                Text(
                                    text = displayMsg,
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .testTag("license_error_text")
                                )
                            }
                        }

                        Button(
                            onClick = { onActivateKey(licenseKeyInput) },
                            enabled = !isBusy && remainingCooldown == 0L && licenseKeyInput.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MamoGlassColors.BlueRoyal,
                                contentColor = Color.White,
                                disabledContainerColor = MamoGlassColors.BlueRoyal.copy(alpha = 0.45f),
                                disabledContentColor = Color.White.copy(alpha = 0.8f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("activate_license_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "جاري التحقق من الخادم...",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (remainingCooldown > 0L) "انتظر ($remainingCooldown ث)" else "تفعيل الترخيص الآن",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.5.sp
                                )
                            }
                        }

                        if (hasRecoverableExpiredLicense) {
                            TextButton(
                                onClick = onCheckRenewal,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("check_license_renewal_button")
                            ) {
                                Text(
                                    text = "هل تم تجديد ترخيصك؟ اضغط للتحقق الآن",
                                    fontFamily = IbmPlexArabicFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MamoGlassColors.BlueRoyal
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Wifi,
                                contentDescription = null,
                                tint = MamoGlassColors.OrangeVibrant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "يتطلب التفعيل اتصالاً بالإنترنت لمرة واحدة فقط، ثم يعمل التطبيق دون إنترنت.",
                                fontFamily = IbmPlexArabicFontFamily,
                                fontSize = 11.5.sp,
                                color = MamoGlassColors.SlateMute,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
