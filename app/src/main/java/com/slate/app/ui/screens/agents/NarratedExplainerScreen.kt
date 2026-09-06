@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.slate.app.ui.screens.agents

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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.slate.app.ai.INDIAN_LANGUAGES
import com.slate.app.speech.Tts
import com.slate.app.ui.components.GlassCard
import com.slate.app.ui.components.PipelineRail
import com.slate.app.ui.kit.AgentHeader
import com.slate.app.ui.kit.AgentRunState
import com.slate.app.ui.kit.Dropdown
import com.slate.app.ui.kit.EmptyState
import com.slate.app.ui.kit.FieldLabel
import com.slate.app.ui.kit.GradePills
import com.slate.app.ui.kit.IndeterminateBar
import com.slate.app.ui.kit.PrimaryAction
import com.slate.app.ui.kit.SectionCard
import com.slate.app.ui.kit.SuccessBanner
import com.slate.app.ui.kit.TextArea
import com.slate.app.ui.kit.runAgent
import com.slate.app.util.Export

private val SECTION_LABEL = Regex("(?im)\\b(HOOK|CONCEPT|EXPLANATION|EXAMPLE|KEY ?POINT|SUMMARY)\\s*:\\s*")

/** Small models leave literal "\n" and "HOOK:" labels in — strip them, then split into speakable parts. */
private fun cleanScript(raw: String): List<String> {
    val text = raw
        .replace("\\n", "\n")
        .replace(SECTION_LABEL, "\n")
        .replace(Regex("```[a-z]*"), "")
        .trim()
    val byPara = text.split(Regex("\\n\\s*\\n|\\n")).map { it.trim() }.filter { it.length > 3 }
    if (byPara.size >= 3) return byPara
    // One blob — fall back to sentence splitting.
    return text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.length > 3 }
}

@Composable
fun NarratedExplainerScreen(onBack: () -> Unit) {
    val spec = remember { AgentCatalog.of(Agent.NARRATION) }
    val context = LocalContext.current
    val app = context.applicationContext as SlateApp
    val ai = remember { app.ai }
    val ctx by app.lessonContext.state.collectAsState()
    val scope = rememberCoroutineScope()
    val run = remember { AgentRunState() }
    val tts = remember { Tts(context) }

    var topic by remember { mutableStateOf("") }
    val grades = remember { mutableStateListOf(ctx.grade) }
    var language by remember { mutableStateOf(ctx.language) }
    var speaking by remember { mutableStateOf(false) }
    var currentLine by remember { mutableIntStateOf(-1) }

    LaunchedEffect(Unit) { runCatching { ai.warmUp() } }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    tts.onLine = { currentLine = it }
    tts.onDone = { speaking = false; currentLine = -1 }

    val lines = remember(run.raw) { cleanScript(run.raw) }

    fun generate() {
        if (topic.isBlank()) return
        tts.stop(); speaking = false; currentLine = -1
        val g = grades.sorted().joinToString(", ").ifBlank { "${ctx.grade}" }
        runAgent(
            scope, ai, Agent.NARRATION,
            "Topic: $topic. For Grade $g students. Language: $language. " +
                "No labels like HOOK or CONCEPT in the output — just the spoken words, short paragraphs.",
            ctx.copy(language = language), spec.stages.size, run, ground = false,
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
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AgentHeader(spec.glyph, spec.title, spec.tagline, spec.accent)

            SectionCard("Explainer configuration", spec.accent) {
                FieldLabel("Concept to explain")
                TextArea(topic, { topic = it }, "e.g. Why the sky is blue, The water cycle, Fractions", minLines = 2)
                Spacer(Modifier.height(14.dp))
                FieldLabel("Target grade")
                GradePills(grades.toSet(), { g -> if (g in grades) grades.remove(g) else grades.add(g) })
                Spacer(Modifier.height(14.dp))
                FieldLabel("Narration language")
                Dropdown(INDIAN_LANGUAGES, language, { language = it; tts.setLanguage(it) })
                Spacer(Modifier.height(16.dp))
                PrimaryAction(
                    "Write the explainer", ::generate, spec.accent,
                    enabled = topic.isNotBlank(), loading = run.running,
                )
                if (run.running) {
                    Spacer(Modifier.height(12.dp)); IndeterminateBar(spec.accent)
                    Spacer(Modifier.height(12.dp)); PipelineRail(spec.stages, run.stage, spec.accent)
                }
            }

            SectionCard("Script", spec.accent) {
                when {
                    run.error != null -> Text("— ${run.error}", color = MaterialTheme.colorScheme.error)
                    !run.hasResult -> EmptyState("Enter a concept and a language, then generate a spoken explainer.")
                    else -> {
                        SuccessBanner("Explainer ready — ${lines.size} parts")
                        Spacer(Modifier.height(12.dp))
                        PrimaryAction(
                            if (speaking) "■  Stop" else "▶  Play narration",
                            onClick = {
                                if (speaking) { tts.stop(); speaking = false; currentLine = -1 }
                                else {
                                    tts.setLanguage(language)
                                    tts.speak(lines)
                                    speaking = true
                                }
                            },
                            accent = spec.accent,
                        )
                        Spacer(Modifier.height(12.dp))
                        lines.forEachIndexed { i, line ->
                            GlassCard(accent = if (i == currentLine) spec.accent else MaterialTheme.colorScheme.outline) {
                                Text(
                                    line,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (i == currentLine) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        PrimaryAction(
                            "Share script",
                            onClick = { Export.shareText(context, "slate-explainer", lines.joinToString("\n\n")) },
                            accent = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
