package com.slate.app.ai

import androidx.compose.ui.graphics.Color

enum class Mode { TEACHER, STUDENT }

/**
 * Presentation + behaviour metadata for each agent: how it looks, and the named
 * pipeline stages it steps through while working (shown as an animated rail).
 * Stage names mirror the TeacherToolkit / Sahayak agent flow diagrams.
 */
data class AgentSpec(
    val agent: Agent,
    val mode: Mode,
    val title: String,
    val tagline: String,
    val accent: Color,
    val glyph: String,          // short symbol for the card badge
    val stages: List<String>,
    val prompt: String,         // placeholder shown in the input
) {
    val lastStage get() = stages.lastIndex
}

object AgentCatalog {

    private val B = Color(0xFF5B8CFF)   // blue
    private val G = Color(0xFF23C4A0)   // green
    private val Y = Color(0xFFF6B93B)   // amber
    private val R = Color(0xFFF2686F)   // red
    private val P = Color(0xFF9B7BFF)   // violet

    val all: List<AgentSpec> = listOf(
        AgentSpec(
            Agent.CONTENT, Mode.TEACHER,
            "Hyper-local content", "Culturally-rooted material in the mother tongue",
            B, "अ",
            listOf("Input processing", "Language detection", "Cultural context", "Content generation"),
            "e.g. \"Photosynthesis for Grade 5 with a farming example\"",
        ),
        AgentSpec(
            Agent.DIFFERENTIATION, Mode.TEACHER,
            "Differentiated material", "One topic, three grade levels",
            G, "≣",
            listOf("Content analysis", "Grade-level adaptation", "Worksheet export"),
            "e.g. \"Long division — below / at / above Grade 5\"",
        ),
        AgentSpec(
            Agent.ASSESSMENT, Mode.STUDENT,
            "Adaptive quiz", "Questions that rise with performance",
            Y, "?",
            listOf("Topic analysis", "Question generation", "Difficulty ladder", "Answer key"),
            "e.g. \"Fractions — 5 questions\"",
        ),
        AgentSpec(
            Agent.GRADING, Mode.TEACHER,
            "Snap to grade", "Mark the class, cluster the mistakes",
            R, "✓",
            listOf("Scan & OCR", "Answer extraction", "Marking", "Misconception clustering"),
            "Paste OCR'd answers, one per line",
        ),
        AgentSpec(
            Agent.PLANNER, Mode.TEACHER,
            "Lesson planner", "A week from the syllabus, NCERT-linked",
            P, "▦",
            listOf("Syllabus scan", "Objective mapping", "Daily breakdown", "NCERT linking"),
            "e.g. \"Chemical reactions and equations\"",
        ),
        AgentSpec(
            Agent.VISUAL_AIDS, Mode.TEACHER,
            "Visual aids", "Blackboard-ready diagrams and flowcharts",
            P, "◈",
            listOf("Concept parsing", "Part breakdown", "Layout", "Labels"),
            "e.g. \"Human heart with labels for all chambers\"",
        ),
        AgentSpec(
            Agent.AR, Mode.STUDENT,
            "AR models", "3D models for spatial subjects",
            B, "⬡",
            listOf("Model search", "Content matching", "Observation prompts"),
            "e.g. \"Human heart\", \"Solar system\", \"Cube net\"",
        ),
        AgentSpec(
            Agent.TUTOR, Mode.STUDENT,
            "Ask the tutor", "Step-by-step help in your language",
            B, "✎",
            listOf("Question analysis", "Curriculum search", "Answer synthesis", "Follow-up"),
            "Ask about any concept you find hard",
        ),
        AgentSpec(
            Agent.DIAGNOSTIC, Mode.STUDENT,
            "Check my mistakes", "Find the gap, fix the path",
            R, "◉",
            listOf("Answer review", "Misconception ID", "Path rerouting"),
            "Paste your wrong answers",
        ),
        AgentSpec(
            Agent.READING, Mode.STUDENT,
            "Reading check", "Fluency, pace and the words to drill",
            G, "♪",
            listOf("Audio capture", "Transcription", "Fluency scoring", "Word drills"),
            "Paste a transcript of the passage read aloud",
        ),
        AgentSpec(
            Agent.KNOWLEDGE, Mode.STUDENT,
            "Knowledge base", "Answers grounded in NCERT",
            P, "❖",
            listOf("Question analysis", "NCERT search", "Answer synthesis"),
            "e.g. \"Why does iron rust?\"",
        ),
        AgentSpec(
            Agent.ANALYTICS, Mode.TEACHER,
            "Class trends", "Where to reteach tomorrow",
            P, "▤",
            listOf("Data intake", "Weak-area detection", "Trend summary", "Reteach focus"),
            "Describe how the class did today",
        ),
        AgentSpec(
            Agent.NARRATION, Mode.TEACHER,
            "Narrated explainer", "A spoken mini-lesson, in any language",
            Y, "▶",
            listOf("Script outline", "Narration draft", "Voice synthesis"),
            "e.g. \"The water cycle for Grade 5\"",
        ),
        AgentSpec(
            Agent.RESOURCES, Mode.STUDENT,
            "Resources", "What to watch, read and practise next",
            G, "☆",
            listOf("Topic analysis", "Curriculum match", "Curated list"),
            "e.g. \"Fractions\"",
        ),
    )

    fun of(agent: Agent): AgentSpec = all.first { it.agent == agent }
    fun forMode(mode: Mode): List<AgentSpec> = all.filter { it.mode == mode }
}
