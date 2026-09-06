package com.slate.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor

/** Renders the first few pages of a PDF to bitmaps for OCR. */
object PdfPages {

    fun render(context: Context, uri: Uri, maxPages: Int = 4, targetWidth: Int = 1600): List<Bitmap> {
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return emptyList()
        pfd.use { fd ->
            val renderer = PdfRenderer(fd)
            val out = ArrayList<Bitmap>()
            val n = minOf(renderer.pageCount, maxPages)
            for (i in 0 until n) {
                renderer.openPage(i).use { page ->
                    val scale = targetWidth.toFloat() / page.width
                    val w = targetWidth
                    val h = (page.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    out += bmp
                }
            }
            renderer.close()
            return out
        }
    }
}
