@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.INDIAN_LANGUAGES
import com.slate.app.ai.Subjects
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.ScanOrPick
import com.slate.app.ui.kit.BulletBlock
import com.slate.app.ui.kit.ChipMultiSelect
import com.slate.app.ui.kit.CurriculumPicker
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.DownloadRow
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.GradePills
import com.slate.app.ui.kit.MetaFooter
import com.slate.app.ui.kit.SimpleAgentScreen
import com.slate.app.ui.kit.SingleField
import com.slate.app.ui.kit.TextArea
import com.slate.app.ui.theme.SigGreen
import com.slate.app.util.Export
import com.slate.app.util.Json
import com.slate.app.util.PdfExport
import com.slate.app.util.Templates
import com.slate.app.util.Json.flexStrings
import com.slate.app.util.Json.objects
import com.slate.app.util.Json.strings

private fun app(ctx: android.content.Context) = ctx.applicationContext as SlateApp

/* ---------------- Differentiated materials ---------------- */

/* DifferentiatedScreen moved to DifferentiatedScreen.kt — needs a per-grade
 * count-enforcement loop that SimpleAgentScreen's single-shot runAgent can't do. */

/* ---------------- Lesson planner ---------------- */

@Composable
fun LessonPlannerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = remember { app(context) }
    val lc = remember { app.lessonContext.state.value }
    val ks = remember { app.ai.knowledge }

    var grade by remember { mutableStateOf(lc.grade) }
    val subjects = remember(grade) {
        ks.subjectsFor(grade).ifEmpty { Subjects.forGrade(grade) }
    }
    var subject by remember(grade) {
        mutableStateOf(subjects.firstOrNull { it.equals(lc.subject, true) } ?: subjects.first())
    }
    var week by remember { mutableStateOf("1") }
    var minutes by remember { mutableStateOf("40") }
    val picked = remember { mutableStateListOf<String>() }
    val chapters = remember(grade, subject) { ks.chapters(grade, subject) }
    var useFeedback by remember { mutableStateOf(true) }

    // Self-rewriting: pull what this class recently struggled with from stored quiz/grading results.
    val feedback = remember(grade, subject) {
        val results = com.slate.app.data.GradeResultsStore(context)
            .forClass("Class $grade")
            .filter { it.subject.equals(subject, true) || it.subject.isBlank() }
        if (results.isEmpty()) null else {
            val weakTopics = results
                .filter { it.total > 0 && it.correct.toFloat() / it.total < 0.6f }
                .map { it.topic }.filter { it.isNotBlank() }.distinct().take(4)
            val misconceptions = results.flatMap { it.misconceptions }
                .groupingBy { it }.eachCount().entries
                .sortedByDescending { it.value }.take(3).map { it.key }
            PlannerFeedback(results.size, weakTopics, misconceptions)
        }
    }

    SimpleAgentScreen(
        agent = Agent.PLANNER, onBack = onBack,
        configTitle = "Plan configuration", outputTitle = "Plan preview",
        emptyHint = "Pick the chapters for the week, then generate the plan.",
        actionLabel = "Generate weekly plan",
        buildInput = {
            val chaps = if (picked.isEmpty()) "the next chapter" else picked.joinToString("; ")
            buildString {
                append("Subject: $subject. Grade $grade. Curriculum: CBSE / NCERT. Week $week. ")
                append("Lesson duration: $minutes minutes. Cover these NCERT chapters this week: $chaps.")
                if (useFeedback && feedback != null && (feedback.weakTopics.isNotEmpty() || feedback.misconceptions.isNotEmpty())) {
                    append("\n\nRECENT CLASS PERFORMANCE (${feedback.count} results):")
                    if (feedback.weakTopics.isNotEmpty())
                        append("\nLow scores on: ${feedback.weakTopics.joinToString(", ")}.")
                    if (feedback.misconceptions.isNotEmpty())
                        append("\nCommon misconceptions: ${feedback.misconceptions.joinToString("; ")}.")
                    append("\nBuild short remediation into this week — revisit these before new content, ")
                    append("use simpler examples and extra practice. In each day's focus, note briefly WHY it was added.")
                }
            }
        },
        config = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("Class")
                    Dropdown((1..12).map { "Grade $it" }, "Grade $grade", { picked.clear(); grade = it.removePrefix("Grade ").trim().toIntOrNull() ?: grade })
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("Subject")
                    Dropdown(subjects, subject, { subject = it; picked.clear() })
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel("Week number"); SingleField(week, { week = it }, "1")
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel("Lesson minutes"); SingleField(minutes, { minutes = it }, "40")
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel(
                if (chapters.isEmpty()) "NCERT chapters — none in the pack for this class/subject"
                else "NCERT chapters (${picked.size} selected)",
            )
            chapters.forEach { ch ->
                val on = ch.title in picked
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { if (on) picked.remove(ch.title) else picked.add(ch.title) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = null)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(ch.title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Chapter ${ch.no} · ${ch.book}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (feedback != null && (feedback.weakTopics.isNotEmpty() || feedback.misconceptions.isNotEmpty())) {
                Spacer(Modifier.height(14.dp))
                GlassCard(accent = SigGreen) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useFeedback, onCheckedChange = { useFeedback = it })
                        Spacer(Modifier.width(4.dp))
                        Text("Adapt to recent class performance", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (feedback.weakTopics.isNotEmpty()) {
                        Text("Low scores: ${feedback.weakTopics.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (feedback.misconceptions.isNotEmpty()) {
                        Text("Misconceptions: ${feedback.misconceptions.joinToString("; ")}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        renderOutput = { raw -> PlanView(raw, context, "$grade", subject) },
        ground = true,
        ctxOverride = { it.copy(grade = grade, subject = subject, chapter = picked.firstOrNull().orEmpty()) },
    )
}

private data class PlannerFeedback(
    val count: Int,
    val weakTopics: List<String>,
    val misconceptions: List<String>,
)

@Composable
private fun PlanView(raw: String, context: android.content.Context, grade: String, subject: String) {
    val o = Json.obj(raw)
    if (o == null) { Text(raw, style = MaterialTheme.typography.bodyMedium); return }
    val days = o.optJSONArray("days")?.objects().orEmpty()
    DownloadRow(
        onPdf = {
            PdfExport.printHtml(
                context, "slate-lesson-plan",
                Templates.lessonPlan(
                    o.optString("title"), grade, subject,
                    o.strings("objectives"),
                    days.map {
                        Templates.Day(it.optString("day"), it.optInt("minutes", 40), it.optString("focus"), it.optString("ncert"))
                    },
                ),
            )
        },
        onHtml = { Export.shareText(context, "slate-lesson-plan", raw) },
    )
    Spacer(Modifier.height(14.dp))
    Text(o.optString("title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(10.dp))
    BulletBlock("Learning objectives", o.strings("objectives"), SigGreen)
    Spacer(Modifier.height(12.dp))
    days.forEach { d ->
        GlassCard {
            Row(Modifier.fillMaxWidth()) {
                Text(d.optString("day"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text("${d.optInt("minutes")} min", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(d.optString("focus"), style = MaterialTheme.typography.bodyMedium)
            val ncert = d.optString("ncert")
            if (ncert.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("NCERT: $ncert", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/* ---------------- Knowledge base ---------------- */

@Composable
fun KnowledgeBaseScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val a = remember { app(context) }
    val lc = remember { a.lessonContext.state.value }
    var question by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(lc.language) }
    var grade by remember { mutableStateOf(lc.grade) }
    var subject by remember { mutableStateOf(lc.subject) }
    var chapter by remember { mutableStateOf("") }
    val sources = remember { mutableStateListOf("NCERT textbooks", "External sources") }
    val qctx = lc.copy(grade = grade, subject = subject, chapter = chapter, language = language)

    SimpleAgentScreen(
        agent = Agent.KNOWLEDGE, onBack = onBack,
        configTitle = "Ask your question", outputTitle = "Answer",
        emptyHint = "Ask anything — the answer is drawn from your bundled NCERT textbooks.",
        actionLabel = "Search knowledge base",
        buildInput = {
            if (question.isBlank()) null
            else "Question: $question\nClass $grade $subject" +
                (if (chapter.isNotBlank()) " — chapter \"$chapter\"" else "") +
                ". Language: $language. Sources: ${sources.joinToString(", ")}."
        },
        config = {
            val primary = MaterialTheme.colorScheme.primary
            CurriculumPicker(grade, { grade = it }, subject, { subject = it }, chapter, { chapter = it })
            Spacer(Modifier.height(14.dp))
            FieldLabel("Language")
            Dropdown(INDIAN_LANGUAGES, language, { language = it })
            Spacer(Modifier.height(14.dp))
            FieldLabel("Search sources")
            ChipMultiSelect(
                listOf("NCERT textbooks", "External sources"),
                sources.toSet(),
                { s -> if (s in sources) sources.remove(s) else sources.add(s) },
                colorOf = { primary },
            )
            Spacer(Modifier.height(14.dp))
            FieldLabel("Your question")
            TextArea(question, { question = it }, "e.g. Tell me about the Pythagoras theorem")
        },
        renderOutput = { raw ->
            RetrievedPassages(a, question, qctx)
            AnswerView(raw)
        },
        ground = true,
        ctxOverride = { qctx },
    )
}

@Composable
private fun RetrievedPassages(a: SlateApp, question: String, lc: com.slate.app.ai.LessonContext) {
    val hits = remember(question) { a.ai.knowledge.search(question, lc, limit = 3) }
    if (hits.isEmpty()) return
    Text(
        "FROM YOUR NCERT PACK",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    hits.forEach { h ->
        GlassCard(accent = MaterialTheme.colorScheme.tertiary) {
            Text(h.citation, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.height(4.dp))
            Text(
                h.text.take(240).let { if (h.text.length > 240) "$it…" else it },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun AnswerView(raw: String) {
    val o = Json.obj(raw)
    if (o == null) { Text(raw, style = MaterialTheme.typography.bodyLarge); return }
    val conf = o.optInt("confidence", 0)
    if (conf > 0) {
        Text("$conf% confidence", style = MaterialTheme.typography.labelMedium, color = SigGreen)
        Spacer(Modifier.height(8.dp))
    }
    Text(o.optString("answer"), style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(14.dp))
    val ncert = o.flexStrings("ncert")
    if (ncert.isNotEmpty()) {
        GlassCard(accent = MaterialTheme.colorScheme.tertiary) {
            Text("NCERT REFERENCES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            ncert.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(8.dp))
    }
    val ext = o.flexStrings("external")
    if (ext.isNotEmpty()) {
        GlassCard(accent = MaterialTheme.colorScheme.secondary) {
            Text("EXTERNAL SOURCES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            ext.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(8.dp))
    }
    val analogies = o.flexStrings("analogies")
    if (analogies.isNotEmpty()) {
        BulletBlock("Simple analogies", analogies, MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(8.dp))
    }
    val explore = o.flexStrings("explore")
    if (explore.isNotEmpty()) BulletBlock("Explore next", explore, MaterialTheme.colorScheme.primary)
}

/* ---------------- Visual aids ---------------- */

@Composable
fun VisualAidsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = com.slate.app.ai.AgentCatalog.of(Agent.VISUAL_AIDS).accent
    val lc = remember { app(context).lessonContext.state.value }
    var desc by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf(lc.grade) }
    var subject by remember { mutableStateOf(lc.subject) }
    var chapter by remember { mutableStateOf("") }
    SimpleAgentScreen(
        agent = Agent.VISUAL_AIDS, onBack = onBack,
        configTitle = "Describe your visual aid", outputTitle = "Diagram",
        emptyHint = "Describe a concept — get a labelled diagram you can copy to the board or print.",
        actionLabel = "Generate diagram",
        buildInput = {
            if (desc.isBlank()) null
            else "$desc\n(For Class $grade $subject" +
                (if (chapter.isNotBlank()) ", chapter \"$chapter\"" else "") + ".)"
        },
        config = {
            CurriculumPicker(grade, { grade = it }, subject, { subject = it }, chapter, { chapter = it })
            Spacer(Modifier.height(14.dp))
            FieldLabel("What should the diagram show?")
            TextArea(desc, { desc = it }, "e.g. The human heart with all four chambers and blood flow")
        },
        ctxOverride = { it.copy(grade = grade, subject = subject, chapter = chapter) },
        renderOutput = { raw ->
            val diagram = remember(raw) { com.slate.app.ui.components.Diagram.parse(raw) }
            if (diagram == null) {
                Text(raw, style = MaterialTheme.typography.bodyMedium)
            } else {
                if (diagram.title.isNotBlank()) {
                    Text(diagram.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                }
                GlassCard { com.slate.app.ui.components.DiagramView(diagram, accent) }
                if (diagram.notes.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    diagram.notes.forEach {
                        Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                DownloadRow(
                    onPdf = {
                        PdfExport.printHtml(
                            context, "slate-diagram",
                            Templates.diagram(
                                diagram.title,
                                diagram.nodes.map { Templates.DiagNode(it.id, it.label, it.x, it.y, it.shape) },
                                diagram.edges.map { Templates.DiagEdge(it.from, it.to, it.label) },
                                diagram.notes,
                            ),
                        )
                    },
                    onHtml = { Export.shareText(context, "slate-diagram", raw) },
                )
            }
        },
    )
}

/* ---------------- AR models — see ARScreen.kt ---------------- */

/* ---------------- Class trends (analytics) ---------------- */

@Composable
fun ClassTrendsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { com.slate.app.data.GradeResultsStore(context) }
    val classes = remember { store.classes() }
    var klass by remember { mutableStateOf(classes.firstOrNull() ?: "") }
    var notes by remember { mutableStateOf("") }

    val rows = remember(klass) { store.forClass(klass) }
    val digest = remember(rows) {
        if (rows.isEmpty()) "" else buildString {
            val totalQ = rows.sumOf { it.total }
            val totalC = rows.sumOf { it.correct }
            append("Class $klass — ${rows.size} graded sessions, ")
            append("${if (totalQ > 0) totalC * 100 / totalQ else 0}% correct overall.\n")
            rows.forEach { r ->
                append("• ${r.topic} (${r.subject}): ${r.correct}/${r.total}")
                if (r.misconceptions.isNotEmpty()) append(" — mistakes: ${r.misconceptions.joinToString("; ")}")
                append("\n")
            }
        }
    }

    SimpleAgentScreen(
        agent = Agent.ANALYTICS, onBack = onBack,
        configTitle = "Class performance", outputTitle = "Trends & reteach focus",
        emptyHint = if (classes.isEmpty())
            "Grade a class in Snap-to-grade first — its results feed this screen."
        else "Pick a class and analyse its stored results.",
        actionLabel = "Analyse class",
        buildInput = {
            val body = (digest + "\n" + notes).trim()
            if (body.isBlank()) null
            else "Analyse this class's real results and give: the top weak topics, which are trending " +
                "worse, and ONE reteach focus for next week.\n\n$body"
        },
        config = {
            if (classes.isNotEmpty()) {
                FieldLabel("Class")
                Dropdown(classes, klass, { klass = it })
                Spacer(Modifier.height(12.dp))
            }
            if (digest.isNotEmpty()) {
                GlassCard {
                    Text("STORED RESULTS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text(digest, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(12.dp))
            }
            FieldLabel("Anything to add (optional)")
            TextArea(notes, { notes = it }, "e.g. group B struggled with word problems today", minLines = 3)
        },
        renderOutput = { raw -> Text(raw, style = MaterialTheme.typography.bodyLarge) },
        ground = true,
        ctxOverride = {
            val g = klass.filter(Char::isDigit).toIntOrNull()
            if (g != null) it.copy(grade = g) else it
        },
    )
}

/* ---------------- Diagnostic ---------------- */

@Composable
fun DiagnosticScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val accent = com.slate.app.ai.AgentCatalog.of(Agent.DIAGNOSTIC).accent
    val lc = remember { app(context).lessonContext.state.value }
    var question by remember { mutableStateOf("") }
    var attempt by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf(lc.grade) }
    var subject by remember { mutableStateOf(lc.subject) }
    var chapter by remember { mutableStateOf("") }
    val mastery = remember(subject, chapter) {
        com.slate.app.data.SkillStore(context).masteryOf(subject, chapter.ifBlank { subject })
    }
    SimpleAgentScreen(
        agent = Agent.DIAGNOSTIC, onBack = onBack,
        configTitle = "Scan the question", outputTitle = "Solution & your mistake",
        emptyHint = "Scan or type a question (and your working) — get the answer, the steps, and where you went wrong.",
        actionLabel = "Solve and check",
        buildInput = {
            if (question.isBlank()) null
            else "QUESTION:\n$question" + if (attempt.isNotBlank()) "\n\nMY ATTEMPT:\n$attempt" else ""
        },
        config = {
            CurriculumPicker(grade, { grade = it }, subject, { subject = it }, chapter, { chapter = it })
            Spacer(Modifier.height(14.dp))
            FieldLabel("Question")
            ScanOrPick(question, { question = it }, accent, "Point the camera at the question, or type it")
            Spacer(Modifier.height(14.dp))
            FieldLabel("Your attempt (optional)")
            TextArea(attempt, { attempt = it }, "What you wrote — so it can spot the mistake", minLines = 2)
        },
        ctxOverride = { it.copy(grade = grade, subject = subject, chapter = chapter, mastery = mastery) },
        renderOutput = { raw ->
            val ctx0 = LocalContext.current
            LaunchedEffect(raw) {
                if (raw.isNotBlank()) {
                    com.slate.app.data.ProgressStore(ctx0).record(com.slate.app.data.ProgressStore.Event.MISTAKE_FIXED)
                }
            }
            Text(raw, style = MaterialTheme.typography.bodyLarge)
        },
        ground = true,
    )
}
