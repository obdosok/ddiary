package com.ddiary.cgmdirect

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/** Reads the signing certificates of the OOP2 package; several signers give their sorted digests joined by commas. */
class AndroidOop2Signature(context: Context) : Oop2Signature {
    private val packageManager = context.packageManager

    override fun currentDigest(): String? = try {
        signers()?.map { sha256Hex(it.toByteArray()) }?.sorted()?.joinToString(",")
    } catch (expected: PackageManager.NameNotFoundException) {
        null
    }

    private fun signers(): Array<android.content.pm.Signature>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageManager.getPackageInfo(Oop2Wire.PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners
        } else {
            packageManager.getPackageInfo(Oop2Wire.PACKAGE, PackageManager.GET_SIGNATURES).signatures
        }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
