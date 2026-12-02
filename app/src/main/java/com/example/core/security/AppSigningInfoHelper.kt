package com.example.core.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

data class AppSigningFingerprints(
    val packageName: String,
    val versionName: String,
    val sha1: String,
    val sha256: String
)

object AppSigningInfoHelper {
    @Suppress("DEPRECATION")
    fun readCurrentAppSigningFingerprints(context: Context): AppSigningFingerprints {
        val pm = context.packageManager
        val pkgName = context.packageName
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()

        val certBytes = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pkgInfo?.signingInfo
                val sigs = if (info?.hasMultipleSigners() == true) {
                    info.apkContentsSigners
                } else {
                    info?.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                pkgInfo?.signatures?.firstOrNull()?.toByteArray()
            }
        }.getOrNull()

        val sha1 = certBytes?.let { formatDigest("SHA-1", it) } ?: "غير متوفر"
        val sha256 = certBytes?.let { formatDigest("SHA-256", it) } ?: "غير متوفر"
        val ver = pkgInfo?.versionName ?: "1.0"
        return AppSigningFingerprints(
            packageName = pkgName,
            versionName = ver,
            sha1 = sha1,
            sha256 = sha256
        )
    }

    private fun formatDigest(algorithm: String, bytes: ByteArray): String {
        val digest = MessageDigest.getInstance(algorithm).digest(bytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
