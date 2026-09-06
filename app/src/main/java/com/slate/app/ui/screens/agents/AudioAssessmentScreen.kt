@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import com.slate.app.SlateApp
import com.slate.app.ai.Agent
import com.slate.app.ai.AgentCatalog
import com.slate.app.ai.INDIAN_LANGUAGES
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.AgentRunState
import com.slate.app.ui.kit.BulletBlock
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.MeterCard
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.ScoreHeadline
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.StatStrip
import com.slate.app.ui.kit.SuccessBanner
import com.slate.app.ui.kit.TextArea
import com.slate.app.ui.kit.runAgent
import com.slate.app.ui.theme.SigGreen
import com.slate.app.util.Json
import com.slate.app.util.Json.objects
import com.slate.app.util.Json.strings

private data class Meter(val name: String, val score: Int, val notes: List<String>)
private data class WordNote(val word: String, val status: String, val note: String)
private data class Reading(
    val overall: Int, val verdict: String, val meters: List<Meter>,
    val analyzed: Int, val issues: Int, val total: Int, val clarity: Int,
    val words: List<WordNote>, val detailed: String,
    val drill: List<String>, val immediate: List<String>, val next: List<String>,
)

private fun parseReading(raw: String): Reading? {
    val o = Json.obj(raw) ?: return null
    val meters = o.optJSONArray("meters")?.objects()?.map {
        Meter(it.optString("name"), it.optInt("score"), it.strings("notes"))
    } ?: emptyList()
    val words = o.optJSONArray("wordAnalysis")?.objects()?.mapNotNull {
        val w = it.optString("word")
        if (w.isBlank()) null else WordNote(w, it.optString("status", "unclear"), it.optString("note"))
    } ?: emptyList()
    val w = o.optJSONObject("words")
    return Reading(
        overall = o.optInt("overall"),
        verdict = o.optString("verdict"),
        meters = meters,
        analyzed = w?.optInt("analyzed") ?: 0,
        issues = w?.optInt("issues") ?: words.count { it.status != "correct" },
        total = w?.optInt("total") ?: 0,
        clarity = w?.optInt("clarity") ?: 0,
        words = words,
        detailed = o.optString("detailed"),
        drill = o.strings("drill"),
        immediate = o.strings("immediate"),
        next = o.strings("next"),
    )
}

@Composable
fun AudioAssessmentScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.READING) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()
    val run = remember { AgentRunState() }
    val stt = remember { com.slate.app.speech.SpeechToText(context) }

    var language by remember { mutableStateOf(ctx.language) }
    var grade by remember { mutableStateOf(ctx.grade) }
    var subject by remember { mutableStateOf(ctx.subject) }
    var passage by remember { mutableStateOf("") }
    var spoken by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var recStart by remember { mutableStateOf(0L) }
    var seconds by remember { mutableStateOf(0) }
    var micError by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { stt.stop() } }
    LaunchedEffect(recording) {
        while (recording) { kotlinx.coroutines.delay(1000); seconds++ }
    }

    fun startRec() {
        micError = null; spoken = ""; seconds = 0; recStart = System.currentTimeMillis(); recording = true
        stt.start(
            language,
            onPartial = { spoken = it },
            onDone = { spoken = it; recording = false },
            onError = { micError = it; recording = false },
        )
    }
    val askMic = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) startRec() else micError = "Microphone permission needed" }

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }
    val result = remember(run.raw, run.hasResult) { if (run.hasResult) parseReading(run.raw) else null }
    LaunchedEffect(result != null) {
        if (result != null) {
            com.slate.app.data.ProgressStore(context).record(com.slate.app.data.ProgressStore.Event.READING_DONE)
        }
    }

    fun analyze() {
        val words = spoken.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        val elapsed = if (seconds > 0) seconds else ((System.currentTimeMillis() - recStart) / 1000).toInt().coerceAtLeast(1)
        val wpm = if (elapsed > 0) words * 60 / elapsed else 0
        val input = "Language: $language. Class $grade $subject. Reading speed: ~$wpm words per minute " +
            "(judge fluency against what is expected for Class $grade).\n" +
            "Target passage:\n${passage.ifBlank { "(not provided)" }}\n\n" +
            "What the student actually said (auto-transcribed):\n${spoken.ifBlank { "(not provided)" }}"
        runAgent(
            scope, ai, Agent.READING, input,
            ctx.copy(grade = grade, subject = subject, language = language),
            spec.stages.size, run,
        )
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
            Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AgentHeader(spec.glyph, spec.title, spec.tagline, spec.accent)

            SectionCard("Assessment configuration", spec.accent) {
                com.slate.app.ui.kit.CurriculumPicker(grade, { grade = it }, subject, { subject = it }, showChapter = false)
                Spacer(Modifier.height(14.dp))
                FieldLabel("Language")
                Dropdown(INDIAN_LANGUAGES, language, { language = it })
                Spacer(Modifier.height(14.dp))
                FieldLabel("Passage to read aloud")
                TextArea(passage, { passage = it }, "Paste the passage from the textbook", minLines = 3)
                Spacer(Modifier.height(16.dp))

                FieldLabel(if (recording) "Recording — ${seconds}s · read the passage now" else "Read aloud")
                PrimaryAction(
                    when {
                        recording -> "Stop recording (${seconds}s)"
                        spoken.isNotBlank() -> "Record again"
                        else -> "Start recording"
                    },
                    onClick = {
                        if (recording) { stt.stop(); recording = false }
                        else askMic.launch(android.Manifest.permission.RECORD_AUDIO)
                    },
                    accent = spec.accent,
                )
                micError?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                }
                if (spoken.isNotBlank() || recording) {
                    Spacer(Modifier.height(10.dp))
                    FieldLabel("Transcript (edit if the recogniser slipped)")
                    TextArea(spoken, { spoken = it }, "…", minLines = 2)
                }
                Spacer(Modifier.height(16.dp))
                PrimaryAction("Analyze reading", ::analyze, spec.accent, enabled = spoken.isNotBlank(), loading = run.running)
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                }
            }

            SectionCard("Overall assessment", spec.accent) {
                when {
                    run.error != null -> Text("— ${run.error}", color = MaterialTheme.colorScheme.error)
                    result == null && !run.hasResult -> EmptyState("Add a passage and transcript, then analyze the reading.")
                    result == null -> Text(run.raw, style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        SuccessBanner("Assessment complete")
                        Spacer(Modifier.height(12.dp))
                        ScoreHeadline(result.overall, result.verdict, spec.accent)
                    }
                }
            }

            if (result != null) {
                result.meters.forEach { m ->
                    MeterCard(m.name, m.score, spec.accent, m.notes)
                }

                GlassCard(accent = spec.accent) {
                    Text("WORD ACCURACY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    StatStrip(
                        listOf(
                            "${result.analyzed}" to "Analyzed",
                            "${result.issues}" to "Issues",
                            "${result.total}" to "Total",
                            "${result.clarity}%" to "Clarity",
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(result.clarity / 100f).height(6.dp)
                                .clip(RoundedCornerShape(3.dp)).background(spec.accent),
                        )
                    }
                }

                if (result.words.isNotEmpty()) {
                    GlassCard(accent = spec.accent) {
                        Text("WORD BY WORD", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        result.words.forEach { wn ->
                            val dot = when (wn.status) {
                                "correct" -> SigGreen
                                "missed" -> MaterialTheme.colorScheme.error
                                else -> spec.accent
                            }
                            Row(verticalAlignment = androidx.compose.ui.Alignment.Top) {
                                Box(
                                    Modifier.padding(top = 6.dp, end = 9.dp).size(8.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape).background(dot),
                                )
                                Column {
                                    Text(
                                        "${wn.word}  ·  ${wn.status}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                    )
                                    if (wn.note.isNotBlank()) {
                                        Text(wn.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }

                if (result.drill.isNotEmpty()) {
                    GlassCard(accent = spec.accent) {
                        Text("WORDS TO DRILL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text(result.drill.joinToString("   •   "), style = MaterialTheme.typography.titleMedium)
                    }
                }

                if (result.detailed.isNotBlank()) {
                    GlassCard(accent = spec.accent) {
                        Text("DETAILED ANALYSIS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Text(result.detailed, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                GlassCard(accent = spec.accent) {
                    BulletBlock("Immediate actions", result.immediate, spec.accent)
                    Spacer(Modifier.height(12.dp))
                    BulletBlock("Next steps", result.next, spec.accent)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
