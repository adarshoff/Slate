@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.data.GradeResultsStore
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.components.ScanOrPick
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.AgentRunState
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.MeterCard
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.SingleField
import com.slate.app.ui.kit.StatStrip
import com.slate.app.ui.kit.SuccessBanner
import com.slate.app.ui.kit.runAgent
import com.slate.app.ui.theme.SigGreen
import com.slate.app.ui.theme.SigRed
import com.slate.app.util.Json
import com.slate.app.util.Json.objects

private data class Marked(val n: Int, val answer: String, val correct: Boolean, val note: String)
private data class GradeReport(
    val marked: List<Marked>, val correct: Int, val total: Int,
    val misconceptions: List<Pair<String, Int>>, val reteach: String,
)

private fun parseGrade(raw: String): GradeReport? {
    val o = Json.obj(raw) ?: return null
    val marked = o.optJSONArray("marked")?.objects()?.map {
        Marked(it.optInt("n"), it.optString("answer"), it.optBoolean("correct"), it.optString("note"))
    } ?: emptyList()
    val mis = o.optJSONArray("misconceptions")?.objects()?.map {
        it.optString("what") to it.optInt("count")
    } ?: emptyList()
    return GradeReport(
        marked = marked,
        correct = o.optInt("correct", marked.count { it.correct }),
        total = o.optInt("total", marked.size),
        misconceptions = mis,
        reteach = o.optString("reteach"),
    )
}

@Composable
fun SnapToGradeScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.GRADING) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()
    val results = remember { GradeResultsStore(context) }
    val run = remember { AgentRunState() }

    var klass by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf(ctx.grade) }
    var subject by remember { mutableStateOf(ctx.subject) }
    var chapter by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var answerKey by remember { mutableStateOf("") }
    var answers by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val gctx = ctx.copy(grade = grade, subject = subject, chapter = chapter)

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }
    val report = remember(run.raw, run.hasResult) { if (run.hasResult) parseGrade(run.raw) else null }

    LaunchedEffect(report) {
        val r = report ?: return@LaunchedEffect
        if (!saved && r.total > 0) {
            results.add(
                GradeResultsStore.Result(
                    klass = klass.ifBlank { "Class $grade" },
                    subject = subject,
                    topic = question.take(60).ifBlank { chapter },
                    kind = "grading",
                    total = r.total,
                    correct = r.correct,
                    misconceptions = r.misconceptions.map { it.first },
                ),
            )
            saved = true
        }
    }

    fun grade() {
        saved = false
        val input = "QUESTION: ${question.ifBlank { "(see answers)" }}\n" +
            "CORRECT ANSWER: ${answerKey.ifBlank { "(you decide)" }}\n\n" +
            "STUDENT ANSWERS (numbered):\n" +
            answers.lines().filter { it.isNotBlank() }.mapIndexed { i, a -> "${i + 1}. $a" }.joinToString("\n")
        // No NCERT grounding — marking student answers needs the question + key, not textbook passages.
        runAgent(scope, ai, Agent.GRADING, input, gctx, spec.stages.size, run, ground = false)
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

            SectionCard("The question", spec.accent) {
                com.slate.app.ui.kit.CurriculumPicker(grade, { grade = it }, subject, { subject = it }, chapter, { chapter = it })
                Spacer(Modifier.height(12.dp))
                FieldLabel("Class section (optional)")
                SingleField(klass, { klass = it }, "e.g. 5A")
                Spacer(Modifier.height(12.dp))
                FieldLabel("Question")
                SingleField(question, { question = it }, "e.g. What is 1/2 + 1/4?")
                Spacer(Modifier.height(12.dp))
                FieldLabel("Correct answer")
                SingleField(answerKey, { answerKey = it }, "e.g. 3/4")
            }

            SectionCard("Student answers", spec.accent) {
                FieldLabel("Scan the sheets, or type one answer per line")
                ScanOrPick(
                    answers,
                    { answers = it },
                    spec.accent,
                    "Photograph the answer sheets — each student's answer on its own line",
                )
                Spacer(Modifier.height(16.dp))
                PrimaryAction(
                    "Grade the class",
                    ::grade,
                    spec.accent,
                    enabled = answers.isNotBlank(),
                    loading = run.running,
                )
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                }
            }

            SectionCard("Class result", spec.accent) {
                when {
                    run.error != null -> Text("— ${run.error}", color = MaterialTheme.colorScheme.error)
                    report == null && !run.hasResult -> EmptyState("Add the answers and grade the class.")
                    report == null -> Text(run.raw, style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        SuccessBanner("Graded ${report.total} · saved to ${klass.ifBlank { "Class $grade" }}")
                        Spacer(Modifier.height(12.dp))
                        StatStrip(
                            listOf(
                                "${report.correct}" to "Correct",
                                "${report.total - report.correct}" to "Wrong",
                                "${if (report.total > 0) report.correct * 100 / report.total else 0}%" to "Score",
                            ),
                        )
                    }
                }
            }

            report?.let { rep ->
                if (rep.misconceptions.isNotEmpty()) {
                    GlassCard(accent = spec.accent) {
                        Text("COMMON MISTAKES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        rep.misconceptions.forEach { (what, count) ->
                            Text("• $what", style = MaterialTheme.typography.bodyMedium)
                            Text("  $count students", style = MaterialTheme.typography.labelSmall, color = SigRed)
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
                if (rep.reteach.isNotBlank()) {
                    GlassCard(accent = SigGreen) {
                        Text("RETEACH FOCUS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Text(rep.reteach, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (rep.marked.isNotEmpty()) {
                    GlassCard {
                        Text("PER STUDENT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        rep.marked.forEach { m ->
                            Text(
                                "${m.n}. ${if (m.correct) "✓" else "✗"}  ${m.answer}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (m.correct) SigGreen else SigRed,
                                fontWeight = FontWeight.Medium,
                            )
                            if (m.note.isNotBlank()) {
                                Text("   ${m.note}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
