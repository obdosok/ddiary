package com.ddiary.app.store

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.ddiary.ui.barcode.BarcodeScanResult
import com.ddiary.ui.barcode.BarcodeScanner
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The Google code scanner from Play services: it runs in its own screen, needs no camera permission and returns only
 * the value (D175). The scanned image never reaches the app.
 */
internal class GmsBarcodeScannerAdapter(private val context: Context) : BarcodeScanner {
    override val available: Boolean by lazy {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }

    override suspend fun scan(): BarcodeScanResult = suspendCancellableCoroutine { continuation ->
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode ->
                val value = barcode.rawValue
                continuation.resume(
                    if (value == null) BarcodeScanResult.Failed(IllegalStateException("no barcode value"))
                    else BarcodeScanResult.Scanned(value),
                )
            }
            .addOnCanceledListener { continuation.resume(BarcodeScanResult.Cancelled) }
            .addOnFailureListener { continuation.resume(BarcodeScanResult.Failed(it)) }
    }
}
