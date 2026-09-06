package com.slate.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * Persistent student progress — points, level, learning streak, activity counters
 * and earned badges. Pure deterministic gamification, no AI. JSON file in filesDir,
 * matching [GradeResultsStore]'s no-Room pattern.
 *
 * One local student per install for now (the phone is the student's).
 */
class ProgressStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "progress.json")

    enum class Event(val points: Int, val label: String) {
        QUIZ_DONE(20, "Quiz completed"),
        QUIZ_PERFECT(30, "Perfect quiz"),
        LESSON_READ(10, "Lesson studied"),
        READING_DONE(15, "Reading practised"),
        MISTAKE_FIXED(15, "Mistake understood"),
        PATH_STEP(10, "Learning step done"),
    }

    data class Progress(
        val points: Int = 0,
        val streakDays: Int = 0,
        val lastActiveDay: String = "",       // ISO date of the last activity
        val quizzes: Int = 0,
        val perfectQuizzes: Int = 0,
        val lessons: Int = 0,
        val readings: Int = 0,
        val mistakesFixed: Int = 0,
        val pathSteps: Int = 0,
        val badges: List<String> = emptyList(),
    ) {
        /** 100 points per level; level 1 at 0-99. */
        val level: Int get() = 1 + points / 100
        val pointsIntoLevel: Int get() = points % 100
        val pointsToNextLevel: Int get() = 100 - pointsIntoLevel
    }

    data class Badge(val id: String, val name: String, val detail: String, val icon: String, val earned: (Progress) -> Boolean)

    /** What changed after an [Event] — for a toast / celebration. */
    data class Update(val progress: Progress, val pointsAdded: Int, val leveledUp: Boolean, val newBadges: List<Badge>)

    fun get(): Progress = runCatching { fromJson(JSONObject(file.readText())) }.getOrDefault(Progress())

    fun record(event: Event): Update {
        val before = get()
        val today = LocalDate.now().toString()
        val yesterday = LocalDate.now().minusDays(1).toString()

        val streak = when (before.lastActiveDay) {
            today -> before.streakDays.coerceAtLeast(1)
            yesterday -> before.streakDays + 1
            else -> 1
        }

        var p = before.copy(
            points = before.points + event.points,
            streakDays = streak,
            lastActiveDay = today,
            quizzes = before.quizzes + if (event == Event.QUIZ_DONE || event == Event.QUIZ_PERFECT) 1 else 0,
            perfectQuizzes = before.perfectQuizzes + if (event == Event.QUIZ_PERFECT) 1 else 0,
            lessons = before.lessons + if (event == Event.LESSON_READ) 1 else 0,
            readings = before.readings + if (event == Event.READING_DONE) 1 else 0,
            mistakesFixed = before.mistakesFixed + if (event == Event.MISTAKE_FIXED) 1 else 0,
            pathSteps = before.pathSteps + if (event == Event.PATH_STEP) 1 else 0,
        )

        val newlyEarned = BADGES.filter { it.id !in p.badges && it.earned(p) }
        if (newlyEarned.isNotEmpty()) p = p.copy(badges = p.badges + newlyEarned.map { it.id })

        file.writeText(toJson(p).toString())
        return Update(
            progress = p,
            pointsAdded = event.points,
            leveledUp = p.level > before.level,
            newBadges = newlyEarned,
        )
    }

    fun badgesWithState(): List<Pair<Badge, Boolean>> {
        val p = get()
        return BADGES.map { it to (it.id in p.badges) }
    }

    private fun fromJson(o: JSONObject) = Progress(
        points = o.optInt("points"),
        streakDays = o.optInt("streakDays"),
        lastActiveDay = o.optString("lastActiveDay"),
        quizzes = o.optInt("quizzes"),
        perfectQuizzes = o.optInt("perfectQuizzes"),
        lessons = o.optInt("lessons"),
        readings = o.optInt("readings"),
        mistakesFixed = o.optInt("mistakesFixed"),
        pathSteps = o.optInt("pathSteps"),
        badges = o.optJSONArray("badges")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
    )

    private fun toJson(p: Progress) = JSONObject().apply {
        put("points", p.points); put("streakDays", p.streakDays); put("lastActiveDay", p.lastActiveDay)
        put("quizzes", p.quizzes); put("perfectQuizzes", p.perfectQuizzes); put("lessons", p.lessons)
        put("readings", p.readings); put("mistakesFixed", p.mistakesFixed); put("pathSteps", p.pathSteps)
        put("badges", JSONArray(p.badges))
    }

    companion object {
        val BADGES = listOf(
            Badge("first_steps", "First Steps", "Finish your first quiz", "🎯") { it.quizzes >= 1 },
            Badge("quiz_5", "Quiz Explorer", "Finish 5 quizzes", "🧭") { it.quizzes >= 5 },
            Badge("quiz_20", "Quiz Master", "Finish 20 quizzes", "👑") { it.quizzes >= 20 },
            Badge("flawless", "Flawless", "Get a perfect score on a quiz", "💎") { it.perfectQuizzes >= 1 },
            Badge("reader_10", "Bookworm", "Study 10 lessons", "📚") { it.lessons >= 10 },
            Badge("reading_champ", "Reading Champion", "Complete 10 reading checks", "🎙️") { it.readings >= 10 },
            Badge("fixer", "Mistake Detective", "Understand 5 of your mistakes", "🔍") { it.mistakesFixed >= 5 },
            Badge("streak_3", "Consistent", "Learn 3 days in a row", "🔥") { it.streakDays >= 3 },
            Badge("streak_7", "Unstoppable", "Learn 7 days in a row", "⚡") { it.streakDays >= 7 },
            Badge("level_5", "Rising Star", "Reach level 5", "🌟") { it.level >= 5 },
        )
    }
}
