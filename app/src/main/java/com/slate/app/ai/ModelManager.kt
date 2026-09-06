package com.slate.app.ai

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Manages on-device model files in filesDir/models/. Multiple models can be
 * installed (Gemma 1B, Qwen 1.5B, Gemma 4B, …); the "active" one is remembered.
 * Models are imported by the user (system file picker) or side-loaded via adb.
 */
class ModelManager(context: Context) {

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "models").apply { mkdirs() }
    private val prefs = appContext.getSharedPreferences("models", Context.MODE_PRIVATE)

    data class Model(val name: String, val sizeMb: Long, val active: Boolean)

    fun list(): List<Model> {
        val active = activeName()
        return dir.listFiles { f -> f.isFile && f.length() > 1_000_000 }
            ?.sortedBy { it.name }
            ?.map { Model(it.name, it.length() / 1_000_000, it.name == active) }
            ?: emptyList()
    }

    /** The file the engine should load, or the legacy default path. */
    val modelFile: File
        get() {
            activeName()?.let { n -> File(dir, n).takeIf { it.exists() }?.let { return it } }
            return list().firstOrNull()?.let { File(dir, it.name) } ?: File(dir, DEFAULT_NAME)
        }

    fun isPresent(): Boolean = list().isNotEmpty() ||
        (File(dir, DEFAULT_NAME).exists() && File(dir, DEFAULT_NAME).length() > 1_000_000)

    fun activeName(): String? = prefs.getString("active", null)

    fun setActive(name: String) = prefs.edit().putString("active", name).apply()

    /** Copy a picked .task/.bin file into the models dir. Returns its name. */
    fun import(uri: Uri, displayName: String?): String {
        val name = (displayName ?: uri.lastPathSegment ?: "model-${System.currentTimeMillis()}.task")
            .substringAfterLast('/').ifBlank { "model.task" }
        val dest = File(dir, name)
        appContext.contentResolver.openInputStream(uri)!!.use { input ->
            dest.outputStream().use { input.copyTo(it, 1 shl 20) }
        }
        setActive(name)
        return name
    }

    fun delete(name: String) {
        File(dir, name).delete()
        if (activeName() == name) prefs.edit().remove("active").apply()
    }

    /**
     * Stream a `.task` model straight from a URL (e.g. a Hugging Face `resolve` link
     * for a LiteRT build) into the models dir, reporting 0f..1f progress. Downloads
     * to a `.part` file and renames on success so a killed download can't look valid.
     * Cancellable via the calling coroutine.
     */
    suspend fun downloadFromUrl(url: String, displayName: String, onProgress: (Float) -> Unit): String =
        withContext(Dispatchers.IO) {
            val name = displayName.substringAfterLast('/').ifBlank { "model.task" }
                .let { if (it.endsWith(".task")) it else "$it.task" }
            val dest = File(dir, name)
            val part = File(dir, "$name.part")
            var conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 30_000
            conn.readTimeout = 60_000
            var redirects = 0
            while (conn.responseCode in 300..399 && redirects++ < 5) {
                val next = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                conn = URL(URL(url), next).openConnection() as HttpURLConnection
                conn.connectTimeout = 30_000
                conn.readTimeout = 60_000
            }
            check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode} from host" }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 20)
                    var read: Int
                    var done = 0L
                    while (input.read(buf).also { read = it } >= 0) {
                        coroutineContext.ensureActive()
                        out.write(buf, 0, read)
                        done += read
                        if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect()
            check(part.length() > 1_000_000) { "downloaded file is too small (${part.length()} bytes)" }
            if (dest.exists()) dest.delete()
            check(part.renameTo(dest)) { "could not finalise the model file" }
            setActive(name)
            onProgress(1f)
            name
        }

    companion object {
        const val DEFAULT_NAME = "gemma3-1b-it-int4.task"

        /** One-tap options. URLs are LiteRT-community `.task` builds on Hugging Face.
         *  Gemma 3 4B is the quality pick — SentencePiece tokenizer (clean Indic scripts),
         *  strong instruction-following; needs ~3 GB and a Snapdragon/flagship GPU to be fast. */
        val CATALOG = listOf(
            Downloadable(
                "Gemma 3n E2B IT (int4) — best quality",
                "On-device flagship: clean Hindi/Tamil/etc, strong reasoning (~3 GB). " +
                    "Accept the Gemma license at huggingface.co/google/gemma-3n-E2B-it-litert-preview first.",
                "https://huggingface.co/google/gemma-3n-E2B-it-litert-preview/resolve/main/gemma-3n-E2B-it-int4.task?download=true",
                "gemma-3n-e2b-it-int4.task",
            ),
            Downloadable(
                "Gemma 2 2B IT (q8) — good, mid-size",
                "SentencePiece → clean Indic; solid worksheets & quizzes (~2.8 GB). Auto-approved on HF login.",
                "https://huggingface.co/litert-community/Gemma2-2B-IT/resolve/main/Gemma2-2B-IT_multi-prefill-seq_q8_ekv1280.task?download=true",
                "gemma2-2b-it-q8.task",
            ),
            Downloadable(
                "Gemma 3 1B IT (int4) — fastest",
                "Smallest and fastest (~0.55 GB); weakest at structured output",
                "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task?download=true",
                "gemma3-1b-it-int4.task",
            ),
        )
    }

    data class Downloadable(val name: String, val note: String, val url: String, val fileName: String)
}
