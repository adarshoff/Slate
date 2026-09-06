@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.data.GradeResultsStore
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.AgentRunState
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.SingleField
import com.slate.app.ui.kit.StatStrip
import com.slate.app.ui.kit.TileGroup
import com.slate.app.ui.kit.runAgentBestOf
import com.slate.app.ui.kit.runAgentCounted
import com.slate.app.ui.theme.SigGreen
import com.slate.app.ui.theme.SigRed
import com.slate.app.util.Json
import com.slate.app.util.Json.objects
import com.slate.app.util.Json.strings
import kotlinx.coroutines.delay

/* ---------------- data ---------------- */

private data class Quiz(val q: String, val options: List<String>, val answer: Int, val points: Int, val explain: String)
private data class Pair2(val term: String, val def: String)

private val QUESTION_OBJ = Regex("""\{[^{}]*?"options"\s*:\s*\[[^\[\]]*\][^{}]*?[}\)]""")
private val STR_FIELD = { key: String -> Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""") }
private val OPTS_FIELD = Regex(""""options"\s*:\s*\[([^\]]*)\]""")
private val INT_FIELD = Regex(""""answer"\s*:\s*"?(\d+)""")
private val PLACEHOLDER_OPTS = setOf(
    "a", "b", "c", "d", "opt1", "opt2", "opt3", "opt4",
    "option 1", "option 2", "option 3", "option 4",
    // the schema example's own words — a small model copies them verbatim
    "first choice", "second choice", "third choice", "fourth choice",
    "the question?", "one line why",
)
private val LETTER_PREFIX = Regex("""^\s*\(?[A-Da-d]\)?[.):]\s+""")


private fun toQuiz(j: org.json.JSONObject): Quiz? {
    val opts = j.optJSONArray("options") ?: return null
    if (opts.length() < 2) return null
    val q = j.optString("q").ifBlank { j.optString("question") }
    if (q.isBlank()) return null
    val texts = (0 until opts.length()).map { opts.optString(it).trim() }
    // A small model sometimes echoes the schema example verbatim — that is not a question.
    if (texts.any { it.lowercase() in PLACEHOLDER_OPTS }) return null
    return Quiz(
        q, texts,
        j.optInt("answer").coerceIn(0, opts.length() - 1),
        j.optInt("points", 10), j.optString("explain"),
    )
}

/** Field-by-field extraction — robust to the malformed JSON a 1B model emits (stray ) , trailing junk). */
private fun salvageOne(fragment: String): Quiz? {
    val q = STR_FIELD("q").find(fragment)?.groupValues?.get(1)
        ?: STR_FIELD("question").find(fragment)?.groupValues?.get(1) ?: return null
    if (q.length < 8) return null
    val optsRaw = OPTS_FIELD.find(fragment)?.groupValues?.get(1) ?: return null
    val opts = Regex(""""((?:[^"\\]|\\.)*)"""").findAll(optsRaw).map { it.groupValues[1].trim() }
        .map { it.replace(LETTER_PREFIX, "") } // drop "A) " / "b." prefixes the model sometimes adds
        .filter { it.isNotBlank() }.toList()
    if (opts.size < 3 || opts.any { it.lowercase() in PLACEHOLDER_OPTS }) return null
    // Prefer a text answer (models get "which option text" right far more often than an index).
    val ansText = STR_FIELD("answer").find(fragment)?.groupValues?.get(1)?.trim()?.replace(LETTER_PREFIX, "")
    val ans = when {
        ansText != null && opts.any { it.equals(ansText, true) } ->
            opts.indexOfFirst { it.equals(ansText, true) }
        ansText != null && opts.any { it.contains(ansText, true) || ansText.contains(it, true) } ->
            opts.indexOfFirst { it.contains(ansText, true) || ansText.contains(it, true) }
        else -> INT_FIELD.find(fragment)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, opts.size - 1) ?: 0
    }
    val explain = STR_FIELD("explain").find(fragment)?.groupValues?.get(1).orEmpty()
    return Quiz(q.trim(), opts, ans.coerceIn(0, opts.size - 1), 10, explain)
}

private fun parseQuiz(raw: String, limit: Int = 5): List<Quiz> {
    // Preferred path: a clean object with a questions array.
    Json.obj(raw)?.optJSONArray("questions")?.let { arr ->
        val clean = (0 until arr.length()).mapNotNull { i ->
            runCatching { arr.getJSONObject(i) }.getOrNull()?.let(::toQuiz)
        }
        if (clean.isNotEmpty()) return clean.take(limit)
    }
    // Salvage path: pull each question object out of the text, field by field.
    val fromObjs = QUESTION_OBJ.findAll(raw).mapNotNull { salvageOne(it.value) }.toList()
    if (fromObjs.isNotEmpty()) return fromObjs.distinctBy { it.q.lowercase() }.take(limit)
    // Last resort: treat the whole response as one question.
    return listOfNotNull(salvageOne(raw))
}
private val PAIR_OBJ = Regex("""\{[^{}]*?"term"\s*:\s*"[^"]+?"[^{}]*?"def"\s*:\s*"[^"]+?"[^{}]*?\}""")

private fun parsePairs(raw: String, limit: Int = 6): List<Pair2> {
    Json.obj(raw)?.optJSONArray("pairs")?.objects()
        ?.map { Pair2(it.optString("term"), it.optString("def")) }
        ?.filter { it.term.isNotBlank() && it.def.isNotBlank() }
        ?.let { if (it.isNotEmpty()) return it.distinctBy { p -> p.term.lowercase() }.take(limit) }
    return PAIR_OBJ.findAll(raw)
        .mapNotNull { m -> runCatching { org.json.JSONObject(m.value) }.getOrNull() }
        .map { Pair2(it.optString("term"), it.optString("def")) }
        .filter { it.term.isNotBlank() && it.def.isNotBlank() }
        .distinctBy { it.term.lowercase() }.take(limit).toList()
}

private fun parseSteps(raw: String): List<String> {
    val steps = Json.obj(raw)?.strings("steps") ?: emptyList()
    return steps.map { it.trim() }.filter { it.length in 3..200 }.distinct().take(6)
}

/* ---------------- re-serialize a topped-up list back to the JSON parseX() reads ---------------- */

private fun wrapQuiz(list: List<Quiz>): String {
    val arr = org.json.JSONArray()
    list.forEachIndexed { i, q ->
        arr.put(
            org.json.JSONObject().apply {
                put("q", q.q); put("options", org.json.JSONArray(q.options))
                put("answer", q.answer)
                put("points", 10 + i * 5) // rising stakes: 10, 15, 20, 25, 30
                put("explain", q.explain)
            },
        )
    }
    return org.json.JSONObject().apply { put("questions", arr) }.toString()
}

private fun wrapPairs(list: List<Pair2>): String {
    val arr = org.json.JSONArray()
    list.forEach { p -> arr.put(org.json.JSONObject().apply { put("term", p.term); put("def", p.def) }) }
    return org.json.JSONObject().apply { put("pairs", arr) }.toString()
}

/* ---------------- screen ---------------- */

@Composable
fun GamifiedQuizScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.ASSESSMENT) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()
    val run = remember { AgentRunState() }
    val results = remember { GradeResultsStore(context) }
    val progress = remember { com.slate.app.data.ProgressStore(context) }

    var topic by remember { mutableStateOf(app.lessonContext.consumePendingTopic() ?: "") }
    var difficulty by remember { mutableStateOf("Medium") }
    var gameType by remember { mutableStateOf("Quiz") }
    var classLabel by remember { mutableStateOf("Class ${ctx.grade}") }
    var count by remember { mutableIntStateOf(5) }
    val gradeNum = classLabel.filter { it.isDigit() }.toIntOrNull() ?: ctx.grade
    val questionCount = count

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }

    fun generate() {
        val t = topic.ifBlank { "the current chapter" }
        // Align the whole prompt to the typed topic, not the home-screen subject,
        // so NCERT grounding pulls the right passages.
        // Two-level difficulty: Grade $gradeNum baseline + this student's mastery on the topic.
        val mastery = com.slate.app.data.SkillStore(context).masteryOf(ctx.subject, t)
        val qctx = ctx.copy(
            grade = gradeNum,
            subject = topic.ifBlank { ctx.subject },
            chapter = topic,
            mastery = mastery,
        )
        val who = "a Class $gradeNum student ($difficulty difficulty for that grade)"
        when (gameType) {
            "Memory" -> {
                val n = questionCount.coerceIn(3, 12)
                runAgentCounted(
                    scope, ai, Agent.ASSESSMENT, qctx, spec.stages.size, run, target = n,
                    buildPrompt = { count, existing ->
                        "Write $count term-and-definition pairs about \"$t\" for $who. " +
                            "Return ONLY a JSON array: [{\"term\":\"a key word\",\"def\":\"a short student-friendly definition\"}]" +
                            (if (existing.isEmpty()) "" else "\nDifferent from: " + existing.joinToString("; ") { it.term })
                    },
                    extract = { r -> parsePairs(r, n) }, dedupeKey = { it.term.trim().lowercase() },
                    wrap = ::wrapPairs, ground = false, perCall = 6,
                )
            }
            "Puzzle" -> {
                val input = "Build an order-the-steps puzzle of one process about \"$t\" for $who. " +
                    "Return ONLY: {\"steps\":[\"step 1\",\"step 2\",\"step 3\",\"step 4\",\"step 5\"]}"
                runAgentBestOf(
                    scope, ai, Agent.ASSESSMENT, input, qctx, spec.stages.size, run,
                    target = 5, countValid = { parseSteps(it).size }, ground = false,
                )
            }
            else -> {
                val n = questionCount.coerceIn(3, 20)
                runAgentCounted(
                    scope, ai, Agent.ASSESSMENT, qctx, spec.stages.size, run, target = n,
                    buildPrompt = { count, existing ->
                        "Write $count multiple-choice quiz questions about \"$t\" for $who, " +
                            "rising in difficulty. Each question has FOUR distinct " +
                            "answer choices as plain text — NO \"A)\" / \"B.\" letter prefixes — exactly one correct.\n" +
                            "\"answer\" must be copied verbatim from one of the four options, and it must be the TRUE answer " +
                            "(re-check each question).\n" +
                            "Return ONLY a JSON array, no prose:\n" +
                            "Example of the SHAPE only — it is about a DIFFERENT topic; never reuse its words:\n" +
                            "[{\"q\":\"Which gas do plants take in during photosynthesis?\","  +
                            "\"options\":[\"Oxygen\",\"Carbon dioxide\",\"Nitrogen\",\"Hydrogen\"],"  +
                            "\"answer\":\"Carbon dioxide\",\"explain\":\"Plants absorb CO2 and release oxygen.\"}]" +
                            (if (existing.isEmpty()) "" else "\nDo NOT repeat these questions:\n" + existing.joinToString("\n") { "- ${it.q}" })
                    },
                    extract = { r -> parseQuiz(r, n) }, dedupeKey = { it.q.trim().lowercase().take(50) },
                    wrap = ::wrapQuiz, ground = false, perCall = 5,
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(spec.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AgentHeader(spec.glyph, spec.title, spec.tagline, spec.accent)

            SectionCard("Generate new game", spec.accent) {
                FieldLabel("Topic / subject")
                SingleField(topic, { topic = it }, "e.g. Fractions, Photosynthesis")
                Spacer(Modifier.height(14.dp))
                FieldLabel("Class")
                Dropdown((1..12).map { "Class $it" }, classLabel, { classLabel = it })
                Spacer(Modifier.height(14.dp))
                FieldLabel("Difficulty (for that class)")
                TileGroup(listOf("Easy", "Medium", "Hard"), difficulty, { difficulty = it }, spec.accent, 3)
                Spacer(Modifier.height(14.dp))
                FieldLabel("Game type")
                TileGroup(listOf("Quiz", "Memory", "Puzzle"), gameType, { gameType = it }, spec.accent, 3)
                if (gameType != "Puzzle") {
                    Spacer(Modifier.height(14.dp))
                    FieldLabel(if (gameType == "Memory") "Number of pairs" else "Number of questions")
                    val unit = if (gameType == "Memory") "pairs" else "questions"
                    val choices = if (gameType == "Memory") listOf(4, 6, 8, 10) else listOf(5, 10, 15, 20)
                    Dropdown(
                        choices.map { "$it $unit" },
                        "${count.coerceIn(choices.first(), choices.last())} $unit",
                        { picked -> picked.filter(Char::isDigit).toIntOrNull()?.let { count = it } },
                    )
                }
                Spacer(Modifier.height(16.dp))
                PrimaryAction("Generate $gameType", ::generate, spec.accent, loading = run.running)
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                    run.note?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, color = spec.accent)
                    }
                }
            }

            when {
                run.error != null -> SectionCard("Game", spec.accent) { Text("— ${run.error}", color = MaterialTheme.colorScheme.error) }
                !run.hasResult -> SectionCard("Game", spec.accent) { EmptyState("Set a topic, pick a game type, and generate.") }
                else -> {
                    val onFinish = { score: Int, total: Int ->
                        results.add(
                            GradeResultsStore.Result(
                                "Class $gradeNum", topic.ifBlank { ctx.subject }, topic.take(50), "quiz", total, score, emptyList(),
                            ),
                        )
                        val ratio = score.toFloat() / total.coerceAtLeast(1)
                        val perfect = ratio >= 0.9f
                        progress.record(
                            if (perfect) com.slate.app.data.ProgressStore.Event.QUIZ_PERFECT
                            else com.slate.app.data.ProgressStore.Event.QUIZ_DONE,
                        )
                        com.slate.app.data.SkillStore(context)
                            .record(ctx.subject, topic.ifBlank { "the current chapter" }, ratio)
                        Unit
                    }
                    when (gameType) {
                        "Memory" -> {
                            val pairs = remember(run.raw) { parsePairs(run.raw, questionCount.coerceIn(3, 12)) }
                            if (pairs.size >= 2) MemoryGame(pairs, spec.accent, onFinish)
                            else SectionCard("Game", spec.accent) { Text(run.raw, style = MaterialTheme.typography.bodyMedium) }
                        }
                        "Puzzle" -> {
                            val steps = remember(run.raw) { parseSteps(run.raw) }
                            if (steps.size >= 3) PuzzleGame(steps, spec.accent, onFinish)
                            else SectionCard("Game", spec.accent) { Text(run.raw, style = MaterialTheme.typography.bodyMedium) }
                        }
                        else -> {
                            val quiz = remember(run.raw) { parseQuiz(run.raw, questionCount.coerceIn(3, 20)) }
                            if (quiz.isNotEmpty()) QuizPlayer(quiz, spec.accent, onFinish)
                            else SectionCard("Game", spec.accent) { Text(run.raw, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/* ---------------- Quiz ---------------- */

@Composable
private fun QuizPlayer(quiz: List<Quiz>, accent: Color, onFinish: (Int, Int) -> Unit) {
    var idx by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var timeLeft by remember { mutableIntStateOf(20) }
    val q = quiz[idx]
    val finished = idx == quiz.lastIndex && picked != null
    val maxScore = quiz.sumOf { it.points } + quiz.size * 5

    LaunchedEffect(idx) { timeLeft = 20 }
    LaunchedEffect(idx, picked) {
        if (picked != null) return@LaunchedEffect
        while (timeLeft > 0) { delay(1000); timeLeft-- }
        if (picked == null) { picked = -1; streak = 0 }
    }
    LaunchedEffect(finished) { if (finished) onFinish(score, maxScore) }

    GlassCard(accent = accent, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.6f))))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Question ${idx + 1}/${quiz.size}", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (picked == null) Text("⏱ ${timeLeft}s", color = Color.White, fontWeight = FontWeight.SemiBold)
            else Text("${q.points} pts", color = Color.White)
        }
        Column(Modifier.padding(16.dp)) {
            if (streak >= 2) {
                Text("🔥 ${streak} streak", color = accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
            }
            Text(q.q, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            q.options.forEachIndexed { i, opt ->
                val state = when {
                    picked == null -> 0
                    i == q.answer -> 1
                    i == picked -> -1
                    else -> 0
                }
                val bg = when (state) { 1 -> SigGreen.copy(alpha = 0.2f); -1 -> SigRed.copy(alpha = 0.2f); else -> MaterialTheme.colorScheme.surfaceVariant }
                val border = when (state) { 1 -> SigGreen; -1 -> SigRed; else -> MaterialTheme.colorScheme.outline }
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp)).background(bg)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, border), RoundedCornerShape(12.dp))
                        .clickable(enabled = picked == null) {
                            picked = i
                            if (i == q.answer) { streak++; score += q.points + (streak - 1).coerceAtMost(5) }
                            else streak = 0
                        }
                        .padding(14.dp),
                ) { Text(opt, style = MaterialTheme.typography.bodyLarge) }
            }
            AnimatedVisibility(visible = picked != null, enter = scaleIn()) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    val correct = picked == q.answer
                    Text(
                        if (correct) "＋${q.points + (streak - 1).coerceIn(0, 5)}  Correct!"
                        else if (picked == -1) "Time's up — the answer is ${('A' + q.answer)}"
                        else "Not quite — the answer is ${('A' + q.answer)}",
                        color = if (correct) SigGreen else SigRed,
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                    )
                    if (q.explain.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(q.explain, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (!finished) PrimaryAction("Next question", { idx++; picked = null }, accent)
                    else Text("Game complete — $score / $maxScore points", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(accent = accent) {
        Text("GAME STATS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        StatStrip(listOf("$score" to "Score", "${idx + 1}/${quiz.size}" to "Question", "$streak" to "Streak"))
    }
}

/* ---------------- Memory ---------------- */

@Composable
private fun MemoryGame(pairs: List<Pair2>, accent: Color, onFinish: (Int, Int) -> Unit) {
    data class Card(val id: Int, val text: String, val pairId: Int)
    val cards = remember(pairs) {
        pairs.take(6).flatMapIndexed { i, p -> listOf(Card(i * 2, p.term, i), Card(i * 2 + 1, p.def, i)) }.shuffled()
    }
    val revealed = remember { mutableStateListOf<Int>() }
    val matched = remember { mutableStateListOf<Int>() }
    var moves by remember { mutableIntStateOf(0) }
    val done = matched.size == cards.size

    LaunchedEffect(revealed.size) {
        if (revealed.size == 2) {
            moves++
            val (a, b) = revealed.map { idx -> cards[idx] }
            if (a.pairId == b.pairId) { matched.addAll(revealed); revealed.clear() }
            else { delay(700); revealed.clear() }
        }
    }
    LaunchedEffect(done) { if (done) onFinish(pairs.size, pairs.size) }

    GlassCard(accent = accent) {
        Text("MEMORY MATCH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text("Match each term to its definition", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.height(320.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            userScrollEnabled = false,
        ) {
            items(count = cards.size) { i ->
                val face = i in revealed || i in matched
                Box(
                    Modifier.aspectRatio(0.8f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (i in matched) SigGreen.copy(alpha = 0.18f) else if (face) accent.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, if (i in matched) SigGreen else MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))
                        .clickable(enabled = !face && revealed.size < 2) { revealed.add(i) }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (face) cards[i].text else "?",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        StatStrip(listOf("${matched.size / 2}/${pairs.size}" to "Matched", "$moves" to "Moves"))
        if (done) {
            Spacer(Modifier.height(10.dp))
            Text("All matched in $moves moves! 🎉", color = SigGreen, fontWeight = FontWeight.Bold)
        }
    }
}

/* ---------------- Puzzle (order the steps) ---------------- */

@Composable
private fun PuzzleGame(steps: List<String>, accent: Color, onFinish: (Int, Int) -> Unit) {
    val shuffled = remember(steps) { steps.mapIndexed { i, s -> i to s }.shuffled() }
    val chosen = remember { mutableStateListOf<Int>() }   // original indices, in tap order
    val done = chosen.size == steps.size
    val correctCount = chosen.mapIndexed { pos, orig -> if (pos == orig) 1 else 0 }.sum()

    LaunchedEffect(done) { if (done) onFinish(correctCount, steps.size) }

    GlassCard(accent = accent) {
        Text("ORDER THE STEPS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text("Tap the steps in the correct order", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))

        chosen.forEachIndexed { pos, orig ->
            val ok = pos == orig
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${pos + 1}.", color = if (done) (if (ok) SigGreen else SigRed) else accent, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(steps[orig], style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }

        if (!done) {
            Spacer(Modifier.height(10.dp))
            shuffled.filter { it.first !in chosen }.forEach { (orig, text) ->
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(10.dp))
                        .clickable { chosen.add(orig) }
                        .padding(12.dp),
                ) { Text(text, style = MaterialTheme.typography.bodyMedium) }
            }
        } else {
            Spacer(Modifier.height(12.dp))
            Text(
                "$correctCount / ${steps.size} in the right place" + if (correctCount == steps.size) " — perfect! 🎉" else "",
                color = if (correctCount == steps.size) SigGreen else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            PrimaryAction("Try again", { chosen.clear() }, accent)
        }
    }
}
