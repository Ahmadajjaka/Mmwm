package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.security.LicenseSecurityVault
import com.example.data.repository.LicenseStatus
import com.example.ui.theme.HeroOrangeCta

/**
 * Customer-facing warning ribbon displayed ONLY when a timed license is within
 * [LicenseSecurityVault.EXPIRY_WARNING_THRESHOLD_DAYS] days of expiring.
 * Contains zero references to owner/admin features.
 */
@Composable
fun LicenseExpiryWarningRibbon(
    licenseStatus: LicenseStatus,
    dismissed: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val envelope = (licenseStatus as? LicenseStatus.Verified)?.envelope
    val daysLeft = envelope?.let { LicenseSecurityVault.daysUntilExpiry(it) }
    val showWarning = !dismissed &&
        envelope != null &&
        LicenseSecurityVault.shouldWarnExpiry(envelope) &&
        daysLeft != null

    AnimatedVisibility(visible = showWarning, modifier = modifier) {
        val message = when {
            daysLeft == null || daysLeft <= 0 ->
                "تنتهي صلاحية ترخيص التطبيق اليوم — يرجى التجديد لتجنب توقف العمل."
            daysLeft == 1 ->
                "تنتهي صلاحية ترخيص التطبيق خلال يوم واحد — يرجى التجديد قريباً."
            daysLeft == 2 ->
                "تنتهي صلاحية ترخيص التطبيق خلال يومين — يرجى التجديد قريباً."
            else ->
                "تنتهي صلاحية ترخيص التطبيق خلال $daysLeft أيام — يرجى التجديد قريباً."
        }
        Surface(
            color = HeroOrangeCta.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, HeroOrangeCta.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("license_expiry_warning_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = HeroOrangeCta,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("license_expiry_warning_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "إخفاء التنبيه",
                        tint = HeroOrangeCta,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
