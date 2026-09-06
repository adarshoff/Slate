package com.slate.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Writes generated content to a shareable file and opens the system share sheet. */
object Export {

    fun shareText(context: Context, baseName: String, content: String) =
        share(context, write(context, "$baseName.txt", content), "text/plain")

    fun shareHtml(context: Context, baseName: String, title: String, body: String) {
        val html = """
            <!doctype html><html><head><meta charset="utf-8">
            <title>$title</title>
            <style>body{font-family:system-ui,Segoe UI,Roboto,sans-serif;max-width:46rem;
            margin:2rem auto;padding:0 1rem;line-height:1.6;white-space:pre-wrap}h1{font-size:1.4rem}</style>
            </head><body><h1>$title</h1>${body.escapeHtml()}</body></html>
        """.trimIndent()
        share(context, write(context, "$baseName.html", html), "text/html")
    }

    private fun write(context: Context, name: String, content: String): android.net.Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, name).apply { writeText(content) }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
    }

    private fun share(context: Context, uri: android.net.Uri, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share / save").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun String.escapeHtml() =
        replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
