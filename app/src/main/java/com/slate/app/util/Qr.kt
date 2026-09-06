package com.slate.app.util

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream

/**
 * QR generation for printable worksheets. The payload is a `slate://` deep link so
 * another Slate phone (or the same one later) can scan the sheet and reopen the exact
 * worksheet — useful on the offline classroom mesh where there is no URL to share.
 */
object Qr {

    /** A monochrome QR [Bitmap] of [content], [size] px square. Null if encoding fails. */
    fun bitmap(content: String, size: Int = 480): Bitmap? = runCatching {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        bmp
    }.getOrNull()

    /** `data:image/png;base64,…` for embedding in the worksheet HTML/PDF. Empty on failure. */
    fun dataUri(content: String, size: Int = 480): String {
        val bmp = bitmap(content, size) ?: return ""
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
