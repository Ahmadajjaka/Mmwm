package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.security.LicenseSecurityVault
import com.example.data.repository.LicenseStatus
import com.example.ui.theme.HeroOrangeCta

/**
 * Customer-facing warning ribbon displayed when:
 * 1) A device clock rollback beyond the 15-minute tolerance is detected (remaining days are frozen).
 * 2) A timed license is within [LicenseSecurityVault.EXPIRY_WARNING_THRESHOLD_DAYS] days of expiring.
 * Contains zero references to owner/admin features.
 */
@Composable
fun LicenseExpiryWarningRibbon(
    licenseStatus: LicenseStatus,
    dismissed: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    nowWallMsOverride: Long? = null,
    elapsedMsOverride: Long? = null,
    bootCountOverride: Int? = null
) {
    val context = LocalContext.current
    val envelope = (licenseStatus as? LicenseStatus.Verified)?.envelope
    val bootCount = remember(context, bootCountOverride) {
        bootCountOverride ?: LicenseSecurityVault.readBootCount(context)
    }
    val clockEval = envelope?.let {
        LicenseSecurityVault.evaluateMonotonicClock(
            envelope = it,
            systemWallMs = nowWallMsOverride ?: System.currentTimeMillis(),
            elapsedMs = elapsedMsOverride ?: SystemClock.elapsedRealtime(),
            bootCount = bootCount
        )
    }
    val daysLeft = if (envelope != null && clockEval != null) {
        LicenseSecurityVault.daysUntilExpiry(envelope, clockEval.effectiveNowMs)
    } else {
        null
    }
    val isClockRollback = envelope != null &&
        (envelope.clockRollbackDetected || clockEval?.rollbackDetected == true)
    val shouldWarnExpiry = if (envelope != null && clockEval != null) {
        LicenseSecurityVault.shouldWarnExpiry(envelope, clockEval.effectiveNowMs) && daysLeft != null
    } else {
        false
    }
    val showWarning = isClockRollback || (!dismissed && shouldWarnExpiry)

    AnimatedVisibility(visible = showWarning, modifier = modifier) {
        val message = if (isClockRollback) {
            val remainingPart = when {
                daysLeft == null -> "يرجى ضبط التاريخ الصحيح"
                daysLeft <= 0 -> "انتهت صلاحية الترخيص — يرجى ضبط التاريخ والتجديد"
                daysLeft == 1 -> "المتبقي المثبّت: يوم واحد — يرجى ضبط التاريخ الصحيح"
                daysLeft == 2 -> "المتبقي المثبّت: يومان — يرجى ضبط التاريخ الصحيح"
                daysLeft in 3..10 -> "المتبقي المثبّت: $daysLeft أيام — يرجى ضبط التاريخ الصحيح"
                else -> "المتبقي المثبّت: $daysLeft يوماً — يرجى ضبط التاريخ الصحيح"
            }
            "تم اكتشاف إرجاع تاريخ الجهاز وتم تثبيت العداد. $remainingPart."
        } else {
            when {
                daysLeft == null || daysLeft <= 0 ->
                    "تنتهي صلاحية ترخيص التطبيق اليوم — يرجى التجديد لتجنب توقف العمل."
                daysLeft == 1 ->
                    "تنتهي صلاحية ترخيص التطبيق خلال يوم واحد — يرجى التجديد قريباً."
                daysLeft == 2 ->
                    "تنتهي صلاحية ترخيص التطبيق خلال يومين — يرجى التجديد قريباً."
                else ->
                    "تنتهي صلاحية ترخيص التطبيق خلال $daysLeft أيام — يرجى التجديد قريباً."
            }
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
                    imageVector = if (isClockRollback) Icons.Filled.Warning else Icons.Filled.Schedule,
                    contentDescription = if (isClockRollback) "تنبيه إرجاع تاريخ الجهاز" else null,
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
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("license_expiry_warning_dismiss_btn")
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
