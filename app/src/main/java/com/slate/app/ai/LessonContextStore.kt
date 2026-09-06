package com.slate.app.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-wide current lesson context (grade 1-12, subject, language).
 * Both the home screen and every agent chat read and edit the same instance.
 */
class LessonContextStore {

    private val _state = MutableStateFlow(LessonContext())
    val state: StateFlow<LessonContext> = _state

    /** A topic handed off from the learning path — the quiz screen consumes it once. */
    @Volatile private var pending: String? = null
    fun requestPractice(topic: String) { pending = topic.trim().ifBlank { null } }
    fun consumePendingTopic(): String? = pending.also { pending = null }

    fun setGrade(grade: Int) = _state.update { current ->
        val g = grade.coerceIn(1, 12)
        val subjects = Subjects.forGrade(g)
        current.copy(
            grade = g,
            subject = if (current.subject in subjects) current.subject else subjects.first(),
        )
    }

    fun setSubject(subject: String) = _state.update { it.copy(subject = subject) }

    fun setLanguage(language: String) = _state.update { it.copy(language = language) }
}
