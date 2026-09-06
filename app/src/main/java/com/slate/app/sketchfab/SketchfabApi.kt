package com.slate.app.sketchfab

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Minimal Sketchfab v3 client. Search needs a token; the embed viewer does not.
 *   GET https://api.sketchfab.com/v3/models?q=…   Authorization: Token <key>
 */
object SketchfabApi {

    data class Model(
        val uid: String,
        val name: String,
        val author: String,
        val thumbnail: String,
        val faces: Int,
    ) {
        val embedUrl get() =
            "https://sketchfab.com/models/$uid/embed?autostart=1&ui_infos=0&ui_watermark=0&ui_hint=0"
        val viewerUrl get() = "https://sketchfab.com/3d-models/$uid"
    }

    suspend fun search(token: String, query: String, count: Int = 24): List<Model> =
        withContext(Dispatchers.IO) {
            val q = URLEncoder.encode(query, "UTF-8")
            // /v3/search relevance-ranks by the query; /v3/models?q= just filters a like-sorted list.
            val url = URL("https://api.sketchfab.com/v3/search?type=models&q=$q&count=$count")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Authorization", "Token $token")
                connectTimeout = 15000
                readTimeout = 20000
            }
            try {
                if (conn.responseCode != 200) {
                    throw RuntimeException("Sketchfab ${conn.responseCode}: ${conn.errorStream?.bufferedReader()?.readText().orEmpty().take(120)}")
                }
                val body = conn.inputStream.bufferedReader().readText()
                val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
                (0 until results.length()).mapNotNull { i ->
                    val o = results.getJSONObject(i)
                    val thumb = o.optJSONObject("thumbnails")?.optJSONArray("images")
                        ?.let { imgs ->
                            (0 until imgs.length()).map { imgs.getJSONObject(it) }
                                .minByOrNull { kotlin.math.abs(it.optInt("width") - 400) }
                                ?.optString("url")
                        }.orEmpty()
                    Model(
                        uid = o.optString("uid"),
                        name = o.optString("name"),
                        author = o.optJSONObject("user")?.optString("displayName")
                            ?: o.optJSONObject("user")?.optString("username") ?: "Unknown",
                        thumbnail = thumb,
                        faces = o.optInt("faceCount"),
                    ).takeIf { it.uid.isNotBlank() }
                }
            } finally {
                conn.disconnect()
            }
        }
}
