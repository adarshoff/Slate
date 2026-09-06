package com.slate.app.util

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Renders an HTML document to a PDF via the system print pipeline
 * (user picks "Save as PDF" / a printer). Used for the template exports.
 */
object PdfExport {

    private var keepAlive: WebView? = null

    fun printHtml(context: Context, jobName: String, html: String) {
        val web = WebView(context)
        web.settings.javaScriptEnabled = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                val adapter = view.createPrintDocumentAdapter(jobName)
                val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                pm.print(
                    jobName,
                    adapter,
                    PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .build(),
                )
                keepAlive = null
            }
        }
        keepAlive = web
        web.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
    }
}
