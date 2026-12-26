package com.example.qr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrPairingHelper {
    private const val QR_PREFIX = "DATODIA:"
    private val inviteCodePattern = Regex("^DT-[A-Z0-9]{4,12}$")

    fun buildQrPayload(inviteCode: String): String =
        "$QR_PREFIX${inviteCode.trim().uppercase()}"

    fun extractInviteCode(rawValue: String): String? {
        val cleaned = rawValue
            .trim()
            .uppercase()
            .removePrefix(QR_PREFIX)
            .trim()
        return if (inviteCodePattern.matches(cleaned)) cleaned else null
    }

    fun generateQrBitmap(
        inviteCode: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.parseColor("#141C18"),
        backgroundColor: Int = Color.WHITE
    ): Bitmap? {
        val clean = inviteCode.trim()
        if (clean.isEmpty() || clean == "..." || clean.contains("Generando", ignoreCase = true) || clean.contains("Sincronizando", ignoreCase = true)) {
            return null
        }
        return try {
            val payload = buildQrPayload(clean)
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
            )
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix[x, y]) foregroundColor else backgroundColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun startQrScan(
        context: Context,
        onCodeScanned: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val options = GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .enableAutoZoom()
                .build()
            val scanner = GmsBarcodeScanning.getClient(context, options)
            scanner.startScan()
                .addOnSuccessListener { barcode ->
                    val raw = barcode.rawValue.orEmpty()
                    val code = extractInviteCode(raw)
                    if (code != null) {
                        onCodeScanned(code)
                    } else {
                        onError("Ese código QR no pertenece a DatoDía.")
                    }
                }
                .addOnFailureListener {
                    onError("No se pudo abrir el escáner QR. Verifica los Servicios de Google Play.")
                }
        } catch (_: Exception) {
            onError("No se pudo iniciar el escáner QR en este dispositivo.")
        }
    }
}
