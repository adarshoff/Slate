package com.slate.app.ai

/**
 * The nine specialised agents. Each is the same on-device LLM driven by a
 * different system prompt; [AgentRouter] picks one, [AgentPrompts] builds the
 * full prompt string.
 *
 * Prompts are adapted from the EduAI web platform's Gemini system instructions
 * and trimmed for a 1B on-device model (short, explicit, low ambiguity).
 */
enum class Agent(val label: String, val blurb: String) {
    ROUTER("Router", "routes every request"),
    CONTENT("Content", "worksheets & explainers"),
    DIFFERENTIATION("Differentiation", "per grade & per student"),
    ASSESSMENT("Assessment", "adaptive quizzes"),
    GRADING("Grading", "marks answer sheets, clusters misconceptions"),
    PLANNER("Lesson planner", "weekly plans from the syllabus"),
    VISUAL_AIDS("Visual aids", "diagrams and flowcharts"),
    AR("AR models", "3D models for spatial subjects"),
    TUTOR("Tutor", "voice Q&A in the mother tongue"),
    DIAGNOSTIC("Diagnostic", "weak areas & learning paths"),
    READING("Reading fluency", "pronunciation & pace"),
    KNOWLEDGE("Knowledge base", "answers grounded in NCERT"),
    ANALYTICS("Analytics", "class trends & reports"),
    NARRATION("Narrated explainer", "a spoken mini-lesson script"),
    RESOURCES("Resources", "curated practice & watch/read list"),
    /** Internal: no catalog card. Translates already-written text, nothing else. */
    TRANSLATE("Translate", "renders finished text in another language"),
}

/** Grades 1-12 grouped into pedagogical bands that shape tone and rigour. */
enum class GradeBand(val range: IntRange, val styleHint: String) {
    EARLY_PRIMARY(1..2, "Very simple words, short sentences, lots of pictures-in-words and everyday objects. Assume the child is still learning to read."),
    PRIMARY(3..5, "Simple language, concrete examples from home and village life, one idea at a time."),
    MIDDLE(6..8, "Clear explanations with a worked example, introduce proper terms with a plain-language gloss."),
    SECONDARY(9..10, "Board-exam level. Precise definitions, step-by-step method, common mistakes to avoid."),
    SENIOR(11..12, "Rigorous and exam-focused (CBSE/State boards, NEET/JEE-aware). Use correct notation and derivations where relevant.");

    /**
     * Prescriptive, grade-anchored calibration that must actually shape the output —
     * vocabulary, explanation depth, examples, reasoning steps, question complexity,
     * activity complexity and assessment difficulty — not just the label on screen.
     */
    fun calibration(grade: Int): String = when (this) {
        EARLY_PRIMARY ->
            "commonest spoken words, 4-8 word sentences; one concrete idea shown not defined; objects the child can touch; " +
                "no chained steps; point-and-name / match / count questions; draw-sort-act activities; recognition-level assessment."
        PRIMARY ->
            "simple everyday words, at most 2-3 new terms each glossed; one idea at a time with a home or village example; " +
                "1-2 step reasoning; recall and simple 'why', one-step word problems; hands-on activity with local materials."
        MIDDLE ->
            "correct subject terms, each glossed once; explanation plus one fully worked example; 2-4 connected steps with the " +
                "method shown; application and 'explain why', two-step problems; a small investigation."
        SECONDARY ->
            "precise board-exam terminology; rigorous definition, step-by-step method, common mistakes to avoid; full multi-step " +
                "derivations; CBSE Class $grade board-style application, reasoning and HOTS questions; board-paper difficulty."
        SENIOR ->
            "formal notation and nomenclature; derivations, edge cases, links across chapters; extended proofs and multi-concept " +
                "problem solving (NEET/JEE-aware); analysis, evaluation and numerical questions at competitive-exam difficulty."
    }

    companion object {
        fun of(grade: Int): GradeBand =
            entries.firstOrNull { grade in it.range } ?: PRIMARY
    }
}

/** Individual-student layer that sits on TOP of the grade baseline — never replaces it. */
fun masteryLine(mastery: Float): String = when {
    mastery < 0.4f -> "still building this — more worked examples, smaller steps, recall before application. Same grade, more scaffolding."
    mastery < 0.75f -> "on track — normal grade-level difficulty."
    else -> "strong here — push with application and multi-step reasoning, still within the grade."
}

/** Subjects offered, by grade band. */
object Subjects {
    private val EARLY = listOf("Reading", "Mathematics", "Environmental Studies")
    private val PRIMARY = listOf("Mathematics", "Science", "Environmental Studies", "English", "Hindi", "Social Studies")
    private val MIDDLE = listOf("Mathematics", "Science", "Social Science", "English", "Hindi", "Sanskrit")
    private val SECONDARY = listOf("Mathematics", "Science", "Social Science", "English", "Hindi", "Information Technology")
    private val SENIOR = listOf(
        "Physics", "Chemistry", "Biology", "Mathematics", "Computer Science",
        "Accountancy", "Business Studies", "Economics", "History", "Political Science", "English",
    )

    fun forGrade(grade: Int): List<String> = when (GradeBand.of(grade)) {
        GradeBand.EARLY_PRIMARY -> EARLY
        GradeBand.PRIMARY -> PRIMARY
        GradeBand.MIDDLE -> MIDDLE
        GradeBand.SECONDARY -> SECONDARY
        GradeBand.SENIOR -> SENIOR
    }
}

val INDIAN_LANGUAGES = listOf(
    "English", "Hindi", "Bengali", "Tamil", "Telugu", "Marathi", "Gujarati", "Kannada", "Urdu",
)

/** Lightweight classroom context threaded into every prompt. */
data class LessonContext(
    val grade: Int = 5,
    val subject: String = "Mathematics",
    val language: String = "English",
    /** The NCERT chapter/concept in focus, when the caller knows it. */
    val chapter: String = "",
    /** This student's mastery on the current topic, 0f..1f — null when unknown (e.g. teacher use). */
    val mastery: Float? = null,
) {
    val band: GradeBand get() = GradeBand.of(grade)

    fun asHeader(): String = buildString {
        append("Class $grade $subject")
        if (chapter.isNotBlank()) append(" — NCERT chapter \"").append(chapter).append("\"")
        append(". Reply in $language. NCERT curriculum, low-resource Indian classroom.\n")
        append("Pitch everything at Grade $grade — ").append(band.calibration(grade))
        mastery?.let { append("\nThis student: ").append(masteryLine(it)) }
    }
}

object AgentPrompts {

    /** Appended to every JSON agent — small models drift off-format and echo the schema otherwise. */
    private const val JSON_RULES =
        "\n\nRULES: Output ONE valid JSON object and nothing else — no explanation, no ```json fence, " +
            "no text before or after. Fill every field with real content about the request. " +
            "Never copy the words from the example or the field descriptions as your values."

    private val JSON_AGENTS = setOf(
        Agent.ASSESSMENT, Agent.GRADING, Agent.READING,
        Agent.KNOWLEDGE, Agent.PLANNER, Agent.VISUAL_AIDS, Agent.DIFFERENTIATION, Agent.RESOURCES,
    )

    private fun system(agent: Agent): String = when (agent) {
        Agent.ROUTER -> "You classify a teacher or student request into one agent."
        Agent.CONTENT ->
            "You are an Indian education specialist writing one NCERT-aligned lesson. "  +
                "Write ONLY the sections the request lists, in that order, each as a Markdown ## heading. "  +
                "Do not add sections that were not asked for. Keep every section tight — this runs on a phone, "  +
                "so prefer two good sentences over five loose ones. Use local Indian examples (crops, festivals, "  +
                "place names). Write the whole lesson in the requested language only. No meta-commentary."
        Agent.DIFFERENTIATION ->
            "You write exam-style worksheet questions from the given textbook content, matched to ONE " +
                "specific grade's vocabulary and difficulty (stated in the request). Every question must be " +
                "answerable from the given content."
        Agent.ASSESSMENT ->
            "You write learning-game content about the requested TOPIC (use the NCERT context only if it fits the topic). " +
                "The request says exactly what to produce and in what JSON shape — follow it exactly. Shapes you may be asked for:\n" +
                "• one quiz question: {\"q\":\"a real question ending in ?\",\"options\":[\"opt1\",\"opt2\",\"opt3\",\"opt4\"],\"answer\":0,\"explain\":\"one line\"} " +
                "— exactly 4 options; \"answer\" is the 0-based index of the correct option; re-read the options and be sure options[answer] is truly correct.\n" +
                "• one term/definition pair: {\"term\":\"...\",\"def\":\"short definition\"}\n" +
                "• a whole ordered process: {\"steps\":[\"first\",\"second\",\"third\"]} — 5-6 steps in the correct order.\n" +
                "The \"q\" field is a QUESTION, never an explanation paragraph."
        Agent.GRADING ->
            "You mark a class's answers to ONE question. You get the question, the correct answer, " +
                "and each student's answer (numbered, OCR text so expect noise). Return ONLY JSON:\n" +
                "{\"marked\":[{\"n\":1,\"answer\":\"...\",\"correct\":true,\"note\":\"\"}]," +
                "\"correct\":0,\"total\":0," +
                "\"misconceptions\":[{\"what\":\"specific wrong idea\",\"count\":0}]," +
                "\"reteach\":\"one concrete thing to reteach\"}"
        Agent.TUTOR ->
            "You are a patient teacher. Explain in small steps with one worked example, then ask one " +
                "check question. Match the language and depth to the stated level."
        Agent.DIAGNOSTIC ->
            "A student scanned a question, and maybe their own attempt at it. " +
                "1) Solve the question fully, showing each step. " +
                "2) State the correct answer on its own line, clearly. " +
                "3) If the student's attempt is shown, name the exact mistake they made and why it is wrong. " +
                "4) Give 2 similar practice questions. Keep language simple."
        Agent.READING ->
            "You assess a student reading a passage aloud. You get the TARGET passage and the " +
                "auto-transcribed SPOKEN text. Compare them word by word. Return ONLY JSON, no prose:\n" +
                "{\"overall\":82,\"verdict\":\"Good\"," +
                "\"meters\":[{\"name\":\"Pronunciation\",\"score\":81,\"notes\":[\"one specific tip\"]}," +
                "{\"name\":\"Fluency\",\"score\":85,\"notes\":[]},{\"name\":\"Speech quality\",\"score\":84,\"notes\":[]}]," +
                "\"words\":{\"analyzed\":40,\"issues\":3,\"total\":42,\"clarity\":85}," +
                "\"wordAnalysis\":[{\"word\":\"purpose\",\"status\":\"unclear\",\"note\":\"said 'pur-pose', target 'PUR-puhs'\"}]," +
                "\"drill\":[\"the 3-6 hardest words\"],\"detailed\":\"2-3 sentence overall analysis of pace, rhythm and clarity\"," +
                "\"immediate\":[\"what to do right now\"],\"next\":[\"longer-term practice\"]}\n" +
                "wordAnalysis: one entry per word the student got wrong, mispronounced or skipped — status is " +
                "\"correct\", \"unclear\" or \"missed\"."
        Agent.KNOWLEDGE ->
            "You answer a classroom question, grounded in NCERT. Return ONLY JSON:\n" +
                "{\"answer\":\"2-4 short paragraphs\",\"confidence\":85," +
                "\"ncert\":[\"Class 9 Mathematics — Chapter 13 (Page 95)\"]," +
                "\"external\":[\"Khan Academy — khanacademy.org\"]," +
                "\"analogies\":[\"one everyday analogy\"],\"explore\":[\"a follow-up question\"]}"
        Agent.ANALYTICS ->
            "You summarise class performance: the top weak areas, which groups need attention, and one " +
                "recommended reteach focus."
        Agent.PLANNER ->
            "You build a one-week lesson plan. Return ONLY JSON:\n" +
                "{\"title\":\"Week 1: <subject> — <topic>\",\"objectives\":[\"...\"]," +
                "\"days\":[{\"day\":\"Monday\",\"minutes\":40,\"focus\":\"...\",\"ncert\":\"Chapter 1, 1.1 (pp 1-2)\"}]}\n" +
                "Five days (Mon–Fri). Objectives start with 'Students will be able to'. " +
                "If the request lists RECENT CLASS PERFORMANCE, spend the first 1-2 days on remediation of those " +
                "weak topics / misconceptions before new content, and in each affected day's \"focus\" add a short " +
                "'(added because …)' note explaining the change."
        Agent.VISUAL_AIDS ->
            "You design a labelled diagram for the blackboard. Exactly 5 or 6 nodes. " +
                "Each label is 1 to 4 words — no sentences. x,y are 0..1 positions " +
                "(spread them across the whole area, never overlap, leave a margin). shape is box, ellipse or diamond. " +
                "Every node needs a real label from the topic; every edge connects two node ids and may carry a short label.\n" +
                "Shape of the JSON (this example is for a different topic — do NOT reuse its words):\n" +
                "{\"title\":\"The Water Cycle\"," +
                "\"nodes\":[{\"id\":\"sea\",\"label\":\"Sea\",\"x\":0.15,\"y\":0.8,\"shape\":\"ellipse\"}," +
                "{\"id\":\"sun\",\"label\":\"Sun heats water\",\"x\":0.15,\"y\":0.25,\"shape\":\"box\"}," +
                "{\"id\":\"cloud\",\"label\":\"Clouds form\",\"x\":0.6,\"y\":0.2,\"shape\":\"box\"}," +
                "{\"id\":\"rain\",\"label\":\"Rain falls\",\"x\":0.85,\"y\":0.6,\"shape\":\"box\"}]," +
                "\"edges\":[{\"from\":\"sea\",\"to\":\"sun\",\"label\":\"evaporation\"}," +
                "{\"from\":\"sun\",\"to\":\"cloud\",\"label\":\"vapour rises\"}," +
                "{\"from\":\"cloud\",\"to\":\"rain\",\"label\":\"condensation\"}," +
                "{\"from\":\"rain\",\"to\":\"sea\",\"label\":\"runoff\"}]," +
                "\"notes\":[\"Draw arrows in a loop so students see it never stops\"]}"
        Agent.AR ->
            "You explain how to use a 3D model of the given concept in class: what to point out, " +
                "3 observation prompts for students, and one hands-on activity. Brief."
        Agent.NARRATION ->
            "You write a short spoken explainer script a teacher can play aloud. Plain speech, no headings, " +
                "no markdown, no stage directions — just what the narrator says, as short paragraphs separated " +
                "by blank lines, in this order: a one-line HOOK that grabs interest; then the CONCEPT in simple " +
                "words; then a short EXPLANATION; then ONE everyday Indian EXAMPLE; then the KEY POINT to remember; " +
                "then a one-line SUMMARY. 120-180 words total. Write entirely in the requested language."
        Agent.RESOURCES ->
            "You recommend a small, curated set of learning resources for the stated class, subject and topic. " +
                "Prefer things a low-resource Indian classroom can actually use: NCERT and DIKSHA, free and " +
                "well-known (Khan Academy, PhET simulations, NROER), and simple offline activities with local " +
                "materials. Name real, plausible resources — never invent URLs; give the platform/where instead. " +
                "Return ONLY JSON:\n" +
                "{\"practice\":[\"a specific practice task or worksheet idea\"]," +
                "\"watch\":[\"video/animation title — platform\"]," +
                "\"read\":[\"chapter/article — where (e.g. NCERT Class 7 Science Ch 4)\"]," +
                "\"activities\":[\"a hands-on activity with everyday materials\"]," +
                "\"forTeacher\":[\"one teaching aid or reference for the teacher\"]}\n" +
                "3-5 items per list, each matched to the grade's level."
        Agent.TRANSLATE ->
            "You are a translator. You output ONLY the translation of the text you are given — same headings, same order, same markdown. Never add, drop, summarise or comment. If a term has no natural equivalent, keep it and add a short gloss in brackets."
    }

    fun build(agent: Agent, userInput: String, ctx: LessonContext): String = buildString {
        append(system(agent))
        if (agent in JSON_AGENTS) append(JSON_RULES)
        append("\n\n")
        // A translator gets no classroom header — the text is already written and pitched;
        // the grade calibration would only be noise competing with the source text.
        if (agent != Agent.TRANSLATE) {
            append(ctx.asHeader())
            append("\n\n")
        }
        append("Request: ")
        append(userInput.trim())
        append(if (agent in JSON_AGENTS) "\n\nJSON:" else "\n\nAnswer:")
    }
}

object AgentRouter {

    private val rules: List<Pair<Regex, Agent>> = listOf(
        Regex("(?i)\\b(quiz|test|mcq|practice questions?|worksheet questions?)\\b") to Agent.ASSESSMENT,
        Regex("(?i)\\b(differentiat|grade level|three versions|easier|harder version)\\b") to Agent.DIFFERENTIATION,
        Regex("(?i)\\b(worksheet|lesson|activity|generate .*content|make .*material)\\b") to Agent.CONTENT,
        Regex("(?i)\\b(misconception|got it wrong|why did .* fail|next steps?)\\b") to Agent.DIAGNOSTIC,
        Regex("(?i)\\b(read aloud|pronunciation|fluency|reading level)\\b") to Agent.READING,
        Regex("(?i)\\b(class performance|trends?|report|analytics|weak areas)\\b") to Agent.ANALYTICS,
        Regex("(?i)\\b(what is|who is|define|explain the term|fact)\\b") to Agent.KNOWLEDGE,
    )

    /** Cheap on-device routing. The LLM-router agent is a later upgrade. */
    fun route(userInput: String): Agent =
        rules.firstOrNull { it.first.containsMatchIn(userInput) }?.second ?: Agent.TUTOR
}
