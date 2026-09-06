package com.slate.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Per-topic skill mastery for the student's adaptive learning path. Deterministic —
 * mastery is an exponential moving average of recent performance (0..1). JSON file,
 * no Room. Fed by quiz results and diagnostics; read by the Learning Path screen.
 */
class SkillStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "skills.json")
    private val alpha = 0.45f // how fast a new result moves mastery

    data class Skill(
        val subject: String,
        val topic: String,
        val mastery: Float,     // 0..1
        val attempts: Int,
        val lastTs: Long,
    ) {
        val band: String get() = when {
            mastery >= 0.8f -> "strong"
            mastery >= 0.5f -> "getting there"
            else -> "focus next"
        }
    }

    fun all(): List<Skill> = read().let { arr ->
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Skill(
                subject = o.optString("subject"),
                topic = o.optString("topic"),
                mastery = o.optDouble("mastery", 0.0).toFloat(),
                attempts = o.optInt("attempts"),
                lastTs = o.optLong("lastTs"),
            )
        }
    }

    /** Record a practice result for a topic. [scoreRatio] is 0..1 (fraction correct). */
    fun record(subject: String, topic: String, scoreRatio: Float) {
        val t = topic.trim().ifBlank { return }
        val s = subject.trim()
        val ratio = scoreRatio.coerceIn(0f, 1f)
        val arr = read()
        var found = false
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("topic").equals(t, true) && o.optString("subject").equals(s, true)) {
                val old = o.optDouble("mastery", 0.0).toFloat()
                val n = o.optInt("attempts")
                val updated = if (n == 0) ratio else old * (1 - alpha) + ratio * alpha
                o.put("mastery", updated.toDouble())
                o.put("attempts", n + 1)
                o.put("lastTs", System.currentTimeMillis())
                found = true
                break
            }
        }
        if (!found) {
            arr.put(
                JSONObject().apply {
                    put("subject", s); put("topic", t)
                    put("mastery", ratio.toDouble()); put("attempts", 1)
                    put("lastTs", System.currentTimeMillis())
                },
            )
        }
        file.writeText(arr.toString())
    }

    /** This student's mastery (0..1) on one topic, or null if they have never attempted it. */
    fun masteryOf(subject: String, topic: String): Float? {
        val t = topic.trim()
        if (t.isBlank()) return null
        return all().firstOrNull {
            it.topic.equals(t, true) && (it.subject.equals(subject.trim(), true) || subject.isBlank())
        }?.mastery
    }

    fun forSubject(subject: String): List<Skill> =
        all().filter { it.subject.equals(subject, true) || subject.isBlank() }
            .sortedWith(compareBy({ it.mastery }, { -it.lastTs }))

    private fun read(): JSONArray =
        runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray())
}
