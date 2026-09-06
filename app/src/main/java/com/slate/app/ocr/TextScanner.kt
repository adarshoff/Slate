package com.slate.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** On-device OCR (ML Kit). Handles images and PDFs. */
object TextScanner {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** OCR any picked image or PDF. Returns the recognised text (pages joined). */
    suspend fun recognize(context: Context, uri: Uri): String = withContext(Dispatchers.Default) {
        val type = context.contentResolver.getType(uri) ?: ""
        if (type.contains("pdf") || uri.toString().lowercase().endsWith(".pdf")) {
            val sb = StringBuilder()
            for (page in PdfPages.render(context, uri)) {
                if (sb.isNotEmpty()) sb.append("\n\n")
                sb.append(recognizeBitmap(page))
            }
            sb.toString()
        } else {
            recognizeImage(InputImage.fromFilePath(context, uri))
        }
    }

    suspend fun recognizeBitmap(bmp: Bitmap): String =
        recognizeImage(InputImage.fromBitmap(bmp, 0))

    private suspend fun recognizeImage(input: InputImage): String =
        suspendCancellableCoroutine { cont ->
            recognizer.process(input)
                .addOnSuccessListener { cont.resume(it.text) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
}
