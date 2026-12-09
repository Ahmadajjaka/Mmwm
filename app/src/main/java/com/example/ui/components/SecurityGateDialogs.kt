package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMamoColors
import kotlinx.coroutines.launch

/**
 * بوابة التحقق برمز PIN المدير (إدارة أحمد نوار المامو) لحماية الإعدادات والتقارير المالية والعمليات الحساسة.
 */
@Composable
fun AdminPinVerificationDialog(
    title: String,
    actionDescription: String,
    onVerifyPin: suspend (String) -> Boolean,
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isChecking) onDismiss() },
        modifier = Modifier.testTag("admin_pin_gate_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = "تحقق رمز المدير",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(title, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = actionDescription,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        if (raw.length <= 8 && raw.all(Char::isDigit)) {
                            pinInput = raw
                            errorMsg = null
                        }
                    },
                    label = { Text("رمز PIN المدير العام") },
                    placeholder = { Text("أدخل رمز PIN المدير") },
                    singleLine = true,
                    isError = errorMsg != null,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                imageVector = if (showPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPin) "إخفاء الرمز" else "إظهار الرمز"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pin_gate_input")
                )

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        color = ext.loss,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.testTag("admin_pin_gate_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = pinInput.trim()
                    if (trimmed.length < 4) {
                        errorMsg = "أدخل رمز PIN مكوّن من 4 أرقام على الأقل"
                        return@Button
                    }
                    isChecking = true
                    errorMsg = null
                    scope.launch {
                        val ok = runCatching { onVerifyPin(trimmed) }.getOrDefault(false)
                        isChecking = false
                        if (ok) {
                            onVerified()
                        } else {
                            errorMsg = "رمز PIN المدير غير صحيح — تم تسجيل المحاولة في سجل التدقيق"
                            pinInput = ""
                        }
                    }
                },
                enabled = !isChecking && pinInput.isNotBlank(),
                modifier = Modifier.testTag("admin_pin_gate_confirm_btn")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text("تحقق ومتابعة")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isChecking,
                modifier = Modifier.testTag("admin_pin_gate_cancel_btn")
            ) {
                Text("إلغاء")
            }
        }
    )
}

/**
 * نافذة تأكيد إضافية للعمليات الحساسة (الإلغاء، الحذف، الجرد اليدوي، مسح/استعادة البيانات).
 */
@Composable
fun SensitiveDoubleConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalMamoColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("sensitive_confirm_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = "تأكيد عملية حساسة",
                tint = if (isDestructive) ext.loss else ext.warning
            )
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodySmall) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) ext.loss else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.testTag("sensitive_confirm_btn")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("sensitive_cancel_btn")
            ) {
                Text("إلغاء")
            }
        }
    )
}
