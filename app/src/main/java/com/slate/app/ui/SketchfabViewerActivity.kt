package com.slate.app.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * A plain full-screen WebView Activity for the Sketchfab embed. WebGL is far more
 * reliable in a real Activity's WebView than in a Compose `AndroidView` (which
 * doesn't drive the 3D canvas's animation frames). Launched from the AR screen.
 */
class SketchfabViewerActivity : ComponentActivity() {

    private var web: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uid = intent.getStringExtra(EXTRA_UID).orEmpty()
        if (uid.isBlank()) { finish(); return }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F1A"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        val w = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0F1A"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                mediaPlaybackRequiresUserGesture = false
                javaScriptCanOpenWindowsAutomatically = true
                loadWithOverviewMode = true
                useWideViewPort = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                userAgentString = userAgentString.replace("; wv", "")
            }
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            loadUrl(
                "https://sketchfab.com/models/$uid/embed" +
                    "?autostart=1&ui_infos=0&ui_watermark=0&ui_hint=0&ui_stop=0&dnt=1",
            )
        }
        web = w
        root.addView(w)

        // Always-visible close button — the WebView has no chrome of its own.
        val dp = { v: Int -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt() }
        val close = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#CC161E33"))
                setStroke(dp(1), Color.parseColor("#553A63D0"))
            }
            val s = dp(44)
            layoutParams = FrameLayout.LayoutParams(s, s).apply {
                gravity = Gravity.TOP or Gravity.START
                topMargin = dp(16)
                marginStart = dp(16)
            }
            setOnClickListener { finish() }
        }
        root.addView(close)
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val v = web
                if (v != null && v.canGoBack()) v.goBack() else finish()
            }
        })
    }

    override fun onDestroy() {
        web?.apply { (parent as? ViewGroup)?.removeView(this); destroy() }
        web = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_UID = "uid"
    }
}
