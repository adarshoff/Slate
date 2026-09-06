package com.slate.app.knowledge

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.slate.app.ai.LessonContext
import java.io.File

/**
 * On-device NCERT retrieval. Loads a pre-built SQLite pack (plain tables — no
 * FTS, because Samsung's system SQLite ships without FTS5) into memory once and
 * scores passages with a lightweight keyword match. ~7k passages ≈ 4 MB RAM.
 * If no pack is present [available] is false and callers skip grounding.
 */
class KnowledgeStore(private val appContext: Context) {

    data class Hit(
        val grade: Int,
        val subject: String,
        val book: String,
        val chapter: String,
        val kind: String,          // body | exercise | summary
        val text: String,
    ) {
        val citation get() = "NCERT Class $grade $subject — $chapter"
    }

    private class Passage(
        val grade: Int, val subject: String, val book: String, val chapter: String,
        val kind: String, val text: String, val lower: String,
    )

    data class ChapterRef(
        val grade: Int, val subject: String, val book: String, val no: Int, val title: String,
    )

    private data class Pack(val passages: List<Passage>, val chapters: List<ChapterRef>)

    private val pack: Pack? by lazy { load() }
    private val corpus: List<Passage>? get() = pack?.passages

    /** Ordered list of the real NCERT chapters for a class + subject. */
    fun chapters(grade: Int, subject: String): List<ChapterRef> {
        val all = pack?.chapters ?: return emptyList()
        val s = subject.trim().lowercase()
        val exact = all.filter { it.grade == grade && it.subject.lowercase() == s }
        if (exact.isNotEmpty()) return exact.sortedBy { it.no }
        // loose match (e.g. "Social Studies" vs "Social Science", "EVS" vs "Environmental Studies")
        return all.filter {
            it.grade == grade &&
                (it.subject.lowercase().contains(s.take(4)) || s.contains(it.subject.lowercase().take(4)))
        }.sortedBy { it.no }
    }

    fun subjectsFor(grade: Int): List<String> =
        pack?.chapters?.filter { it.grade == grade }?.map { it.subject }?.distinct()?.sorted() ?: emptyList()

    fun available(): Boolean = !corpus.isNullOrEmpty()

    fun stats(): String {
        val c = corpus ?: return "no pack"
        val chapters = c.map { it.grade to it.chapter }.distinct().size
        return "$chapters chapters"
    }

    fun search(query: String, ctx: LessonContext?, limit: Int = 5): List<Hit> {
        val c = corpus ?: return emptyList()
        val terms = TERM_RE.split(query.lowercase())
            .filter { it.length > 2 && it !in STOP }
            .distinct()
        if (terms.isEmpty()) return emptyList()

        val band = ctx?.let { (it.grade - 1)..(it.grade + 1) }

        val scored = c.asSequence().mapNotNull { p ->
            var distinct = 0
            var total = 0
            for (t in terms) {
                var idx = p.lower.indexOf(t)
                if (idx < 0) continue
                distinct++
                while (idx >= 0) { total++; idx = p.lower.indexOf(t, idx + t.length) }
            }
            if (distinct == 0) return@mapNotNull null
            var score = distinct * 10.0 + total + (if (p.kind == "body") 1.0 else 0.0)
            if (band != null && p.grade in band) score += 8.0
            score to p
        }.sortedByDescending { it.first }.take(limit)

        return scored.map { (_, p) ->
            Hit(p.grade, p.subject, p.book, p.chapter, p.kind, p.text)
        }.toList()
    }

    /** A compact context block to prepend to an agent prompt. Kept small — on a
     *  CPU-bound on-device model, every prefill token is time. */
    fun contextBlock(query: String, ctx: LessonContext?, limit: Int = 3): String {
        val hits = search(query, ctx, limit)
        if (hits.isEmpty()) return ""
        return buildString {
            append("NCERT context (use it, cite the chapter):\n")
            hits.forEachIndexed { i, h ->
                append("[").append(i + 1).append("] ").append(h.citation).append("\n")
                append(h.text.take(480)).append("\n\n")
            }
        }
    }

    fun citations(query: String, ctx: LessonContext?, limit: Int = 4): List<String> =
        search(query, ctx, limit).map { it.citation }.distinct()

    private fun load(): Pack? {
        val target = File(appContext.filesDir, "ncert.db")
        val stamp = File(appContext.filesDir, "ncert.db.stamp")
        try {
            val assetSize = appContext.assets.open("ncert.db").use { it.available().toLong() }
            val current = stamp.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() ?: 0L
            if (!target.exists() || (assetSize > 0 && assetSize != current)) {
                appContext.assets.open("ncert.db").use { input ->
                    target.outputStream().use { input.copyTo(it, 1 shl 16) }
                }
                stamp.writeText(target.length().toString())
            }
        } catch (_: Exception) {
            // no bundled pack
        }
        if (!target.exists()) return null

        val db = runCatching {
            SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY)
        }.getOrNull() ?: return null

        return db.use { d ->
            val passages = ArrayList<Passage>(8000)
            d.rawQuery(
                """
                SELECT c.class, c.subject, c.book, c.title, p.kind, p.text
                FROM passages p JOIN chapters c ON c.id = p.chapter_id
                """.trimIndent(),
                null,
            ).use { cur ->
                while (cur.moveToNext()) {
                    val text = cur.getString(5) ?: continue
                    passages += Passage(
                        grade = cur.getInt(0),
                        subject = cur.getString(1) ?: "",
                        book = cur.getString(2) ?: "",
                        chapter = cur.getString(3) ?: "",
                        kind = cur.getString(4) ?: "body",
                        text = text,
                        lower = text.lowercase(),
                    )
                }
            }
            val chapters = ArrayList<ChapterRef>(300)
            d.rawQuery(
                "SELECT class, subject, book, chapter_no, title FROM chapters ORDER BY class, subject, chapter_no",
                null,
            ).use { cur ->
                while (cur.moveToNext()) {
                    chapters += ChapterRef(
                        grade = cur.getInt(0),
                        subject = cur.getString(1) ?: "",
                        book = cur.getString(2) ?: "",
                        no = cur.getInt(3),
                        title = cur.getString(4) ?: "Chapter ${cur.getInt(3)}",
                    )
                }
            }
            Pack(passages, chapters)
        }
    }

    companion object {
        private val TERM_RE = Regex("[^\\p{L}\\p{N}]+")
        private val STOP = setOf(
            "the", "and", "for", "with", "what", "why", "how", "does", "are", "was",
            "explain", "about", "tell", "give", "this", "that", "from", "into", "your",
            // prompt-scaffolding words — they must not match textbook passages
            "quiz", "format", "topic", "difficulty", "medium", "hard", "easy", "band",
            "memory", "puzzle", "game", "grade", "class", "question", "questions",
            "student", "students", "answer", "option", "options", "steps", "step",
        )
    }
}
