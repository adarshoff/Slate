package com.slate.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight per-class store of graded results (Snap-to-grade) and quiz scores.
 * JSON file in filesDir — no Room dependency. Feeds Class trends.
 */
class GradeResultsStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "grade-results.json")

    data class Result(
        val klass: String,
        val subject: String,
        val topic: String,
        val kind: String,          // "grading" | "quiz"
        val total: Int,
        val correct: Int,
        val misconceptions: List<String>,
        val ts: Long = System.currentTimeMillis(),
    )

    fun add(r: Result) {
        val arr = readArray()
        arr.put(
            JSONObject().apply {
                put("klass", r.klass); put("subject", r.subject); put("topic", r.topic)
                put("kind", r.kind); put("total", r.total); put("correct", r.correct)
                put("misconceptions", JSONArray(r.misconceptions)); put("ts", r.ts)
            },
        )
        file.writeText(arr.toString())
    }

    fun all(): List<Result> = readArray().let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Result(
                klass = o.optString("klass"),
                subject = o.optString("subject"),
                topic = o.optString("topic"),
                kind = o.optString("kind", "grading"),
                total = o.optInt("total"),
                correct = o.optInt("correct"),
                misconceptions = o.optJSONArray("misconceptions")?.let { m ->
                    (0 until m.length()).map { m.getString(it) }
                } ?: emptyList(),
                ts = o.optLong("ts"),
            )
        }
    }

    fun classes(): List<String> = all().map { it.klass }.filter { it.isNotBlank() }.distinct().sorted()

    fun forClass(klass: String): List<Result> = all().filter { it.klass == klass }.sortedBy { it.ts }

    private fun readArray(): JSONArray =
        runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray())
}
