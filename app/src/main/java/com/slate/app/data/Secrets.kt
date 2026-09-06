package com.slate.app.data

import android.content.Context

/**
 * Optional API keys the user can add in Settings:
 *  - Sketchfab token: enables real 3D-model search (AR).
 *  - Gemini key: "connected mode" — upgrades photo-math, handwriting grading,
 *    image generation and best-quality multilingual when online.
 * Everything works without them; they only add capability.
 */
class Secrets(context: Context) {

    private val p = context.applicationContext.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    var sketchfabToken: String
        get() = p.getString("sketchfab", "") ?: ""
        set(v) = p.edit().putString("sketchfab", v.trim()).apply()

    var geminiKey: String
        get() = p.getString("gemini", "") ?: ""
        set(v) = p.edit().putString("gemini", v.trim()).apply()

    val hasSketchfab get() = sketchfabToken.isNotBlank()
    val connected get() = geminiKey.isNotBlank()
}
